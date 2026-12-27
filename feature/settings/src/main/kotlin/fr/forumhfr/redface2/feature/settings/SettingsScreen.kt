package fr.forumhfr.redface2.feature.settings

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.forumhfr.redface2.core.domain.preferences.isChristmasSeason
import fr.forumhfr.redface2.core.model.editor.ImagePickerMode
import fr.forumhfr.redface2.core.model.editor.WritingSurfacePreset
import fr.forumhfr.redface2.core.ui.browser.HfrLinkHandlingStatus
import fr.forumhfr.redface2.core.ui.browser.hfrLinkHandlingStatus
import fr.forumhfr.redface2.core.ui.browser.openAppDefaultLinkSettings
import fr.forumhfr.redface2.core.ui.settings.RedfaceSettingsListItem
import fr.forumhfr.redface2.core.ui.settings.RedfaceSettingsSearchTopBar
import fr.forumhfr.redface2.core.ui.settings.shell.SettingsHomeScreen
import fr.forumhfr.redface2.core.ui.theme.rememberForumToday
import java.time.LocalDate

/**
 * #494 — root of the redesigned settings catalogue.
 *
 * A `Scaffold` + [RedfaceSettingsSearchTopBar] + `LazyColumn`, replacing the former
 * `Surface` / `verticalScroll` + stack of `Card`s. The catalogue is structured in sections; rows are
 * either toggles (a trailing `Switch`, wired straight to [SettingsViewModel.submit]) or navigation
 * rows (a trailing chevron, routing to a sub-page). The « Démarrage » block is rendered inline at the
 * root (it is a category picker, not a sub-page). Heavy areas — Proxy, Maintenance, Affichage, Images,
 * Compte/À propos — are sub-pages reached from navigation rows.
 *
 * Search is a local `rememberSaveable` state (no DataStore persistence): the catalogue is mapped to a
 * pure [SettingsSearchableSection] list and filtered via [filterSettingsSections]. Each kept item is
 * rendered by id from a `renderers` map, so the pure (testable) filter and the Compose rendering stay
 * decoupled. Future (disabled) rows stay searchable; gated rows (e.g. the DT inspector while the DT
 * section is off) are `visible = false` and excluded.
 *
 * Two distinct ViewModels coexist in this nav entry: [viewModel] (preferences) and
 * [startScreenViewModel] (#458 « Démarrage ») — both `hiltViewModel()` in the same `ViewModelStore`.
 */
@Composable
@Suppress("LongParameterList") // racine v2 : 6 sous-pages + onOpenCategory + 2 VMs + slots, chacun distinct.
fun SettingsScreen(
    onOpenProxy: () -> Unit,
    onOpenMaintenance: () -> Unit,
    onOpenDisplay: () -> Unit,
    onOpenImages: () -> Unit,
    onOpenAccountAbout: () -> Unit,
    onOpenBlacklist: () -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenAppIcon: () -> Unit = {},
    onOpenColors: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    debugOverlayAvailable: Boolean = false,
    onOpenSanctions: () -> Unit = {},
    isAuthenticated: Boolean = false,
    modifier: Modifier = Modifier,
    topBarActions: @Composable (() -> Unit)? = null,
    viewModel: SettingsViewModel = hiltViewModel(),
    startScreenViewModel: StartScreenSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val startScreenState by startScreenViewModel.state.collectAsStateWithLifecycle()
    SettingsRoot(
        state = state,
        onIntent = viewModel::submit,
        startScreenState = startScreenState,
        onStartScreenIntent = startScreenViewModel::submit,
        onOpenProxy = onOpenProxy,
        onOpenMaintenance = onOpenMaintenance,
        onOpenDisplay = onOpenDisplay,
        onOpenAppIcon = onOpenAppIcon,
        onOpenColors = onOpenColors,
        onOpenDiagnostics = onOpenDiagnostics,
        debugOverlayAvailable = debugOverlayAvailable,
        onOpenImages = onOpenImages,
        onOpenAccountAbout = onOpenAccountAbout,
        onOpenSanctions = onOpenSanctions,
        isAuthenticated = isAuthenticated,
        onOpenBlacklist = onOpenBlacklist,
        onOpenCategory = onOpenCategory,
        modifier = modifier,
        topBarActions = topBarActions,
    )
}

// 12 navigation/intent callbacks + state make the explicit surface; grouping them behind an object
// would hide the call site. The two VMs are observed in [SettingsScreen]; this content is the
// stateless catalogue body so it stays previewable/testable without Hilt.
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongParameterList", "LongMethod", "CyclomaticComplexMethod")
@Composable
internal fun SettingsRoot(
    state: SettingsState,
    onIntent: (SettingsIntent) -> Unit,
    startScreenState: StartScreenSettingsState,
    onStartScreenIntent: (StartScreenSettingsIntent) -> Unit,
    onOpenProxy: () -> Unit,
    onOpenMaintenance: () -> Unit,
    onOpenDisplay: () -> Unit,
    onOpenImages: () -> Unit,
    onOpenAccountAbout: () -> Unit,
    onOpenBlacklist: () -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenAppIcon: () -> Unit = {},
    onOpenColors: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    debugOverlayAvailable: Boolean = false,
    onOpenSanctions: () -> Unit = {},
    isAuthenticated: Boolean = false,
    modifier: Modifier = Modifier,
    topBarActions: @Composable (() -> Unit)? = null,
) {
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }

    // System/gesture back closes the active search (without popping the Settings route, which is what
    // nav3 would otherwise do). Disabled when search is closed so normal back navigation proceeds.
    BackHandler(enabled = searchActive) {
        searchActive = false
        query = ""
    }

    // #494 v2 — idle : racine « catégories d'abord » (catégories regroupées en familles). Le pill de
    // recherche bascule en mode recherche qui réutilise le filtre/renderers du catalogue (ci-dessous).
    if (!searchActive) {
        SettingsHomeScreen(
            groups = rememberSettingsCategoryGroups(),
            searchPlaceholder = stringResource(R.string.settings_search_placeholder),
            menuContentDescription = stringResource(R.string.settings_menu_content_description),
            searchContentDescription = stringResource(R.string.settings_search_open),
            onMenuClick = null, // hamburger gardé mais désactivé : rôle à définir (#494 v2)
            onSearchClick = { searchActive = true },
            onCategoryClick = { id ->
                routeSettingsCategory(id, onOpenDisplay, onOpenImages, onOpenAccountAbout, onOpenCategory)
            },
            modifier = modifier,
            accountSlot = topBarActions,
        )
        return
    }

    // The renderable catalogue: each row carries its search metadata AND its Compose renderer. The
    // pure model fed to [filterSettingsSections] is derived from it (so the filter stays Android-free).
    val context = LocalContext.current
    val sections = buildSettingsCatalogue(
        state = state,
        onIntent = onIntent,
        startScreenState = startScreenState,
        onStartScreenIntent = onStartScreenIntent,
        onOpenProxy = onOpenProxy,
        onOpenMaintenance = onOpenMaintenance,
        onOpenDisplay = onOpenDisplay,
        onOpenAppIcon = onOpenAppIcon,
        onOpenColors = onOpenColors,
        onOpenDiagnostics = onOpenDiagnostics,
        debugOverlayAvailable = debugOverlayAvailable,
        onOpenImages = onOpenImages,
        onOpenAccountAbout = onOpenAccountAbout,
        onOpenSanctions = onOpenSanctions,
        isAuthenticated = isAuthenticated,
        onOpenBlacklist = onOpenBlacklist,
        hfrLinkStatus = rememberHfrLinkHandlingStatus(),
        onOpenHfrLinkSettings = { openAppDefaultLinkSettings(context) },
    )
    val renderers: Map<String, @Composable () -> Unit> = sections
        .flatMap { it.items }
        .associate { it.searchable.id to it.render }
    val filtered = filterSettingsSections(sections.map { it.toSearchable() }, query)

    // #494 — effet « résultats sous la barre » (idiome M3) : pinnedScrollBehavior + nestedScroll sur le
    // Scaffold → la barre prend sa teinte surfaceContainer quand la liste de résultats défile dessous.
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            RedfaceSettingsSearchTopBar(
                labels = rememberSettingsSearchTopBarLabels(),
                searchActive = searchActive,
                query = query,
                onQueryChange = { query = it },
                onSearchActiveChange = { active ->
                    searchActive = active
                    if (!active) query = ""
                },
                scrollBehavior = scrollBehavior,
                actions = { topBarActions?.invoke() },
            )
        },
    ) { innerPadding ->
        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.settings_search_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                // #494 PR3 — résultats À PLAT : chaque résultat porte son origine (catégorie) en fil
                // d'Ariane, et garde son contrôle éditable inline. Plus de regroupement par en-tête de
                // section : l'origine vit sur chaque ligne. Les radios de raccourci restent dans un
                // même groupe nommé, y compris quand la recherche exclut « Aucun ».
                filtered.forEach { section ->
                    val shortcuts = section.items.filter { it.isEditorShortcut }
                    if (shortcuts.isNotEmpty()) {
                        item(key = "res:editor_shortcuts") {
                            SettingsSearchResult(origin = section.title) {
                                EditorShortcutGroup { shortcuts.forEach { renderers[it.id]?.invoke() } }
                            }
                        }
                    }
                    items(section.items.filterNot { it.isEditorShortcut }, key = { "res:${it.id}" }) { item ->
                        SettingsSearchResult(origin = section.title, render = renderers[item.id])
                    }
                }
            }
        }
    }
}

/**
 * A flattened search result (#494 PR3) : the row's own editable control kept inline, preceded by a
 * « fil d'Ariane » naming the [origin] category. Grouping by section header is dropped in search mode
 * so each result self-describes — useful when results from different categories interleave. [render]
 * is the catalogue renderer looked up by id; it is never expected to be null (every filtered item has
 * a renderer), but it stays nullable so a stale id degrades to just the breadcrumb instead of crashing.
 */
@Composable
private fun SettingsSearchResult(origin: String, render: (@Composable () -> Unit)?) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = origin,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )
        render?.invoke()
    }
}

/** A catalogue row: its pure search metadata plus the Compose renderer that draws it. */
internal data class SettingsCatalogueRow(
    val searchable: SettingsSearchableItem,
    val render: @Composable () -> Unit,
)

/** A catalogue section paired with its renderable rows. */
internal data class SettingsCatalogueSection(
    val id: String,
    val title: String,
    val items: List<SettingsCatalogueRow>,
) {
    fun toSearchable(): SettingsSearchableSection =
        SettingsSearchableSection(id = id, title = title, items = items.map { it.searchable })
}

/**
 * #1032 — resolves whether Redface 2 is the default handler for HFR links, re-read on every ON_RESUME
 * so the row description reflects a change the user just made in the system « Ouvrir par défaut »
 * screen (which does not recompose Settings on its own). The Android-bound read stays here in
 * `:feature:settings`; the pure R3 decision and the settings Intent live in `:core:ui/browser`.
 */
@Composable
internal fun rememberHfrLinkHandlingStatus(): HfrLinkHandlingStatus {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var status by remember { mutableStateOf(hfrLinkHandlingStatus(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                status = hfrLinkHandlingStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return status
}

/**
 * Builds the root catalogue from resolved strings + [state]. Keeps the search metadata and the
 * renderer side by side so a row is described once. Toggle rows wire straight to [onIntent]; nav rows
 * route to a sub-page.
 */
@Suppress("LongMethod", "LongParameterList")
@Composable
internal fun buildSettingsCatalogue(
    state: SettingsState,
    onIntent: (SettingsIntent) -> Unit,
    startScreenState: StartScreenSettingsState,
    onStartScreenIntent: (StartScreenSettingsIntent) -> Unit,
    onOpenProxy: () -> Unit,
    onOpenMaintenance: () -> Unit,
    onOpenDisplay: () -> Unit,
    onOpenImages: () -> Unit,
    onOpenAccountAbout: () -> Unit,
    onOpenBlacklist: () -> Unit,
    onOpenAppIcon: () -> Unit = {},
    onOpenColors: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    debugOverlayAvailable: Boolean = false,
    onOpenSanctions: () -> Unit = {},
    isAuthenticated: Boolean = false,
    hfrLinkStatus: HfrLinkHandlingStatus = HfrLinkHandlingStatus.UNKNOWN,
    onOpenHfrLinkSettings: () -> Unit = {},
    today: LocalDate = rememberForumToday(),
): List<SettingsCatalogueSection> = listOf(
    // Réseau et cache.
    SettingsCatalogueSection(
        id = "network",
        title = stringResource(R.string.settings_section_network),
        items = listOf(
            navRow(
                id = "proxy",
                title = stringResource(R.string.settings_nav_proxy),
                description = stringResource(R.string.settings_nav_proxy_description),
                keywords = searchTerms(PROXY_LABELS, PROXY_SYNONYMS),
                onClick = onOpenProxy,
            ),
            navRow(
                id = "maintenance",
                title = stringResource(R.string.settings_nav_maintenance),
                description = stringResource(R.string.settings_nav_maintenance_description),
                // The MPStorage inspector only exists in this page when the DT section is on, so only
                // surface its label to search in that case (avoids a dead-end result).
                keywords = searchTerms(
                    MAINTENANCE_LABELS +
                        listOf(R.string.settings_mpstorage_inspector_title).filter { state.showDtSection } +
                        listOf(R.string.settings_debug_bounds_overlay_title).filter { debugOverlayAvailable },
                    MAINTENANCE_SYNONYMS,
                ),
                onClick = onOpenMaintenance,
            ),
            navRow(
                id = "hfr_link_default_app",
                title = stringResource(R.string.settings_nav_hfr_links),
                // #1032 — description dynamique selon l'état lu, rafraîchie à l'ON_RESUME par l'appelant
                // (retour de l'écran système « Ouvrir par défaut ») via [rememberHfrLinkHandlingStatus].
                description = when (hfrLinkStatus) {
                    HfrLinkHandlingStatus.DEFAULT_HANDLER ->
                        stringResource(R.string.settings_nav_hfr_links_description_default)
                    HfrLinkHandlingStatus.NOT_DEFAULT ->
                        stringResource(R.string.settings_nav_hfr_links_description_not_default)
                    HfrLinkHandlingStatus.UNKNOWN ->
                        stringResource(R.string.settings_nav_hfr_links_description_unknown)
                },
                keywords = listOf("lien", "defaut", "navigateur", "hfr", "ouvrir", "app"),
                onClick = onOpenHfrLinkSettings,
            ),
            toggleRow(
                id = "always_ask_link_app",
                title = stringResource(R.string.settings_always_ask_link_app_title),
                description = stringResource(R.string.settings_always_ask_link_app_description),
                checked = state.alwaysAskLinkApp,
                enabled = !state.isUpdatingAlwaysAskLinkApp,
                errorRes = R.string.settings_always_ask_link_app_persist_failed
                    .takeIf { state.alwaysAskLinkAppError },
                onCheckedChange = { onIntent(SettingsIntent.AlwaysAskLinkAppChanged(it)) },
            ),
            plainRow(
                id = "hfr_link_firefox_help",
                title = stringResource(R.string.settings_hfr_links_firefox_title),
                description = stringResource(R.string.settings_hfr_links_firefox_help),
            ),
            futureRow(
                id = "future_data_saver",
                title = stringResource(R.string.settings_future_data_saver),
            ),
            futureRow(
                id = "future_image_cache_size",
                title = stringResource(R.string.settings_future_image_cache_size),
            ),
            futureRow(
                id = "future_clear_cache_on_start",
                title = stringResource(R.string.settings_future_clear_cache_on_start),
            ),
            futureRow(
                id = "future_offline_mode",
                title = stringResource(R.string.settings_future_offline_mode),
            ),
        ),
    ),
    // Démarrage (rendered inline — category picker, not a sub-page).
    SettingsCatalogueSection(
        id = "start",
        title = stringResource(R.string.settings_section_start),
        items = listOf(
            SettingsCatalogueRow(
                searchable = SettingsSearchableItem(
                    id = "start_screen",
                    title = stringResource(R.string.settings_start_screen_title),
                    description = stringResource(R.string.settings_start_screen_intro),
                    keywords = searchTerms(START_SCREEN_LABELS, START_SCREEN_SYNONYMS),
                ),
                render = { StartScreenPreferencesCard(state = startScreenState, onIntent = onStartScreenIntent) },
            ),
            futureRow(
                id = "future_resume_last_topic",
                title = stringResource(R.string.settings_future_resume_last_topic),
            ),
        ),
    ),
    // Affichage (sub-page).
    SettingsCatalogueSection(
        id = "display",
        title = stringResource(R.string.settings_section_display),
        items = listOf(
            navRow(
                id = "display_nav",
                title = stringResource(R.string.settings_nav_display),
                description = stringResource(R.string.settings_nav_display_description),
                keywords = searchTerms(DISPLAY_LABELS, DISPLAY_SYNONYMS),
                onClick = onOpenDisplay,
            ),
            // Its own row, so that a colour or the Christmas look opens the page that holds it.
            navRow(
                id = "colors_nav",
                title = stringResource(R.string.settings_nav_colors),
                description = stringResource(R.string.settings_nav_colors_description),
                keywords = colorsSearchTerms(today),
                onClick = onOpenColors,
            ),
            navRow(
                id = "display_launcher_icon",
                title = stringResource(R.string.settings_display_launcher_icon_title),
                description = stringResource(R.string.settings_display_launcher_icon_help),
                keywords = searchTerms(APP_ICON_LABELS, APP_ICON_SYNONYMS),
                onClick = onOpenAppIcon,
            ),
            futureRow(
                id = "future_classic_theme",
                title = stringResource(R.string.settings_future_classic_theme),
            ),
            futureRow(
                id = "future_smiley_size",
                title = stringResource(R.string.settings_future_smiley_size),
            ),
            futureRow(
                id = "future_show_avatars",
                title = stringResource(R.string.settings_future_show_avatars),
            ),
        ),
    ),
    // Drapeaux (inline toggles).
    SettingsCatalogueSection(
        id = "flags",
        title = stringResource(R.string.settings_section_flags),
        items = listOf(
            toggleRow(
                id = "flags_group_by_category",
                title = stringResource(R.string.settings_flags_group_by_category_title),
                description = if (state.flagsPerTabOverride) {
                    stringResource(R.string.settings_flags_global_layout_disabled_by_per_tab_override)
                } else {
                    stringResource(R.string.settings_flags_group_by_category_description)
                },
                checked = state.flagsGroupByCategory,
                enabled = state.canToggleFlagsGroupByCategory,
                errorRes = R.string.settings_flags_group_by_category_persist_failed
                    .takeIf { state.flagsGroupByCategoryError },
                onCheckedChange = { onIntent(SettingsIntent.FlagsGroupByCategoryChanged(it)) },
            ),
            toggleRow(
                id = "flags_hide_read",
                title = stringResource(R.string.settings_flags_hide_read_categories_title),
                description = if (state.flagsPerTabOverride) {
                    stringResource(R.string.settings_flags_global_layout_disabled_by_per_tab_override)
                } else {
                    stringResource(R.string.settings_flags_hide_read_categories_description)
                },
                checked = state.flagsHideReadCategories,
                enabled = state.canToggleFlagsHideReadCategories,
                errorRes = R.string.settings_flags_hide_read_categories_persist_failed
                    .takeIf { state.flagsHideReadCategoriesError },
                onCheckedChange = { onIntent(SettingsIntent.FlagsHideReadCategoriesChanged(it)) },
            ),
            toggleRow(
                id = "flags_per_tab_override",
                title = stringResource(R.string.settings_flags_per_tab_override_title),
                description = stringResource(R.string.settings_flags_per_tab_override_description),
                checked = state.flagsPerTabOverride,
                enabled = state.canToggleFlagsPerTabOverride,
                errorRes = R.string.settings_flags_per_tab_override_persist_failed
                    .takeIf { state.flagsPerTabOverrideError },
                onCheckedChange = { onIntent(SettingsIntent.FlagsPerTabOverrideChanged(it)) },
            ),
            toggleRow(
                id = "flags_show_dt_section",
                title = stringResource(R.string.settings_flags_show_dt_section_title),
                description = stringResource(R.string.settings_flags_show_dt_section_description),
                checked = state.showDtSection,
                enabled = state.canToggleShowDtSection,
                errorRes = R.string.settings_flags_show_dt_section_persist_failed
                    .takeIf { state.showDtSectionError },
                onCheckedChange = { onIntent(SettingsIntent.ShowDtSectionChanged(it)) },
            ),
            toggleRow(
                id = "flags_auto_refresh",
                title = stringResource(R.string.settings_flags_auto_refresh_title),
                description = stringResource(R.string.settings_flags_auto_refresh_description),
                checked = state.flagsAutoRefresh,
                enabled = state.canToggleFlagsAutoRefresh,
                errorRes = R.string.settings_flags_auto_refresh_persist_failed
                    .takeIf { state.flagsAutoRefreshError },
                onCheckedChange = { onIntent(SettingsIntent.FlagsAutoRefreshChanged(it)) },
            ),
            toggleRow(
                id = "flags_scroll_top_on_topic_return",
                title = stringResource(R.string.settings_flags_scroll_top_on_topic_return_title),
                description = stringResource(R.string.settings_flags_scroll_top_on_topic_return_description),
                checked = state.flagsScrollTopOnTopicReturn,
                enabled = state.canToggleFlagsScrollTopOnTopicReturn,
                errorRes = R.string.settings_flags_scroll_top_on_topic_return_persist_failed
                    .takeIf { state.flagsScrollTopOnTopicReturnError },
                onCheckedChange = { onIntent(SettingsIntent.FlagsScrollTopOnTopicReturnChanged(it)) },
            ),
            toggleRow(
                id = "flags_funny_empty_state",
                title = stringResource(R.string.settings_flags_funny_empty_state_title),
                description = stringResource(R.string.settings_flags_funny_empty_state_description),
                checked = state.funnyEmptyState,
                enabled = state.canToggleFunnyEmptyState,
                errorRes = R.string.settings_flags_funny_empty_state_persist_failed
                    .takeIf { state.funnyEmptyStateError },
                onCheckedChange = { onIntent(SettingsIntent.FunnyEmptyStateChanged(it)) },
            ),
            futureRow(
                id = "future_flags_sort",
                title = stringResource(R.string.settings_future_flags_sort),
            ),
            futureRow(
                id = "future_flags_mark_read_on_scroll",
                title = stringResource(R.string.settings_future_flags_mark_read_on_scroll),
            ),
            futureRow(
                id = "future_flags_by_subcategory",
                title = stringResource(R.string.settings_future_flags_by_subcategory),
            ),
        ),
    ),
    // Sujet et lecture (inline toggles).
    SettingsCatalogueSection(
        id = "topic",
        title = stringResource(R.string.settings_section_topic),
        items = listOf(
            toggleRow(
                id = "topic_topbar_auto_hide",
                title = stringResource(R.string.settings_topic_topbar_auto_hide_title),
                description = stringResource(R.string.settings_topic_topbar_auto_hide_description),
                checked = state.topicTopBarAutoHide,
                enabled = state.canToggleTopicTopBarAutoHide,
                errorRes = R.string.settings_topic_topbar_auto_hide_persist_failed
                    .takeIf { state.topicTopBarAutoHideError },
                onCheckedChange = { onIntent(SettingsIntent.TopicTopBarAutoHideChanged(it)) },
                keywords = listOf("masquer la barre en défilant"),
            ),
            toggleRow(
                id = "topic_page_fabs",
                title = stringResource(R.string.settings_topic_page_fabs_title),
                description = stringResource(R.string.settings_topic_page_fabs_description),
                checked = state.topicPageFabs,
                enabled = state.canToggleTopicPageFabs,
                errorRes = R.string.settings_topic_page_fabs_persist_failed.takeIf { state.topicPageFabsError },
                onCheckedChange = { onIntent(SettingsIntent.TopicPageFabsChanged(it)) },
            ),
            toggleRow(
                id = "topic_polls_expanded",
                title = stringResource(R.string.settings_topic_polls_expanded_title),
                description = stringResource(R.string.settings_topic_polls_expanded_description),
                checked = state.topicPollsExpanded,
                enabled = state.canToggleTopicPollsExpanded,
                errorRes = R.string.settings_topic_polls_expanded_persist_failed
                    .takeIf { state.topicPollsExpandedError },
                onCheckedChange = { onIntent(SettingsIntent.TopicPollsExpandedChanged(it)) },
            ),
            toggleRow(
                id = "topic_unanswered_polls_expanded",
                title = stringResource(R.string.settings_topic_unanswered_polls_expanded_title),
                description = stringResource(R.string.settings_topic_unanswered_polls_expanded_description),
                checked = state.topicUnansweredPollsExpanded,
                enabled = state.canToggleTopicUnansweredPollsExpanded,
                errorRes = R.string.settings_topic_unanswered_polls_expanded_persist_failed
                    .takeIf { state.topicUnansweredPollsExpandedError },
                onCheckedChange = { onIntent(SettingsIntent.TopicUnansweredPollsExpandedChanged(it)) },
            ),
            toggleRow(
                id = "topic_signatures",
                title = stringResource(R.string.settings_topic_signatures_title),
                description = stringResource(R.string.settings_topic_signatures_description),
                checked = state.topicSignatures,
                enabled = state.canToggleTopicSignatures,
                errorRes = R.string.settings_topic_signatures_persist_failed
                    .takeIf { state.topicSignaturesError },
                onCheckedChange = { onIntent(SettingsIntent.TopicSignaturesChanged(it)) },
            ),
            // #332 — replaces the former `future_collapse_quotes` placeholder, now shipped.
            toggleRow(
                id = "fold_long_quotes",
                title = stringResource(R.string.settings_fold_long_quotes_title),
                description = stringResource(R.string.settings_fold_long_quotes_description),
                checked = state.foldLongQuotes,
                enabled = state.canToggleFoldLongQuotes,
                errorRes = R.string.settings_fold_long_quotes_persist_failed
                    .takeIf { state.foldLongQuotesError },
                onCheckedChange = { onIntent(SettingsIntent.FoldLongQuotesChanged(it)) },
            ),
            // #884 — posts en pleine largeur (bord à bord, sans encart), arbitrage passe images.
            toggleRow(
                id = "full_width_posts",
                title = stringResource(R.string.settings_full_width_posts_title),
                description = stringResource(R.string.settings_full_width_posts_description),
                checked = state.fullWidthPosts,
                enabled = state.canToggleFullWidthPosts,
                errorRes = R.string.settings_full_width_posts_persist_failed
                    .takeIf { state.fullWidthPostsError },
                onCheckedChange = { onIntent(SettingsIntent.FullWidthPostsChanged(it)) },
                keywords = listOf("posts en pleine largeur"),
            ),
            toggleRow(
                id = "ego_quote",
                title = stringResource(R.string.settings_ego_quote_title),
                description = stringResource(R.string.settings_ego_quote_description),
                checked = state.egoQuoteEnabled,
                enabled = state.canToggleEgoQuote,
                errorRes = R.string.settings_ego_quote_persist_failed.takeIf { state.egoQuoteError },
                onCheckedChange = { onIntent(SettingsIntent.EgoQuoteChanged(it)) },
            ),
            toggleRow(
                id = "ego_post",
                title = stringResource(R.string.settings_ego_post_title),
                description = stringResource(R.string.settings_ego_post_description),
                checked = state.egoPostEnabled,
                enabled = state.canToggleEgoPost,
                errorRes = R.string.settings_ego_post_persist_failed.takeIf { state.egoPostError },
                onCheckedChange = { onIntent(SettingsIntent.EgoPostChanged(it)) },
            ),
            // #105 — afficher l'ascenseur de lecture (sujets et MP), retour bêta styx42.
            toggleRow(
                id = "show_scrollbar",
                title = stringResource(R.string.settings_show_scrollbar_title),
                description = stringResource(R.string.settings_show_scrollbar_description),
                checked = state.showScrollbar,
                enabled = state.canToggleShowScrollbar,
                errorRes = R.string.settings_show_scrollbar_persist_failed
                    .takeIf { state.showScrollbarError },
                onCheckedChange = { onIntent(SettingsIntent.ShowScrollbarChanged(it)) },
            ),
            // #509/#1037 — nav row to the « Utilisateurs masqués » sub-page: it acts on what the topic
            // shows, so it sits with the reading settings, not among the upcoming extensions.
            navRow(
                id = "ext_blacklist",
                title = stringResource(R.string.settings_blacklist_title),
                description = stringResource(R.string.settings_blacklist_description),
                keywords = searchTerms(BLACKLIST_LABELS, BLACKLIST_SYNONYMS),
                onClick = onOpenBlacklist,
            ),
            futureRow(
                id = "future_open_external_in_app",
                title = stringResource(R.string.settings_future_open_external_in_app),
            ),
            futureRow(
                id = "future_autoplay_animations",
                title = stringResource(R.string.settings_future_autoplay_animations),
            ),
        ),
    ),
    // Édition et publication (inline toggle).
    SettingsCatalogueSection(
        id = "editing",
        title = stringResource(R.string.settings_section_editing),
        items = editorShortcutRows(state, onIntent) + listOf(
            toggleRow(
                id = "confirm_before_posting",
                title = stringResource(R.string.settings_confirm_before_posting_title),
                description = stringResource(R.string.settings_confirm_before_posting_description),
                checked = state.confirmBeforePosting,
                enabled = state.canToggleConfirmBeforePosting,
                errorRes = R.string.settings_confirm_before_posting_persist_failed
                    .takeIf { state.confirmBeforePostingError },
                onCheckedChange = { onIntent(SettingsIntent.ConfirmBeforePostingChanged(it)) },
            ),
            // #806 — writing-surface radio group (3 single-choice rows, one per preset). The
            // group picks WHICH surface a write action opens ; the quote-cards toggle below picks
            // how citations RENDER inside it — deliberately separate copy so the two don't blur.
            radioRow(
                id = "writing_surface_sheet",
                title = stringResource(R.string.settings_writing_surface_sheet),
                description = stringResource(R.string.settings_writing_surface_sheet_description),
                keywords = listOf(
                    stringResource(R.string.settings_writing_surface_title),
                    "feuille",
                    "réponse rapide",
                    "plein écran",
                    "éditeur",
                ),
                selected = state.writingSurfacePreset == WritingSurfacePreset.SHEET,
                enabled = state.canChangeWritingSurfacePreset,
                onSelect = { onIntent(SettingsIntent.SetWritingSurfacePreset(WritingSurfacePreset.SHEET)) },
                groupTitle = stringResource(R.string.settings_writing_surface_title),
            ),
            radioRow(
                id = "writing_surface_sheet_except_quotes",
                title = stringResource(R.string.settings_writing_surface_sheet_except_quotes),
                description = stringResource(R.string.settings_writing_surface_sheet_except_quotes_description),
                keywords = listOf(
                    stringResource(R.string.settings_writing_surface_title),
                    "feuille",
                    "citation",
                    "plein écran",
                    "éditeur",
                ),
                selected = state.writingSurfacePreset == WritingSurfacePreset.SHEET_EXCEPT_QUOTES,
                enabled = state.canChangeWritingSurfacePreset,
                onSelect = {
                    onIntent(SettingsIntent.SetWritingSurfacePreset(WritingSurfacePreset.SHEET_EXCEPT_QUOTES))
                },
            ),
            radioRow(
                id = "writing_surface_full_editor",
                title = stringResource(R.string.settings_writing_surface_full_editor),
                description = stringResource(R.string.settings_writing_surface_full_editor_description),
                keywords = listOf(
                    stringResource(R.string.settings_writing_surface_title),
                    "feuille",
                    "plein écran",
                    "éditeur",
                ),
                selected = state.writingSurfacePreset == WritingSurfacePreset.FULL_EDITOR,
                enabled = state.canChangeWritingSurfacePreset,
                onSelect = { onIntent(SettingsIntent.SetWritingSurfacePreset(WritingSurfacePreset.FULL_EDITOR)) },
                errorRes = R.string.settings_writing_surface_persist_failed
                    .takeIf { state.writingSurfacePresetError },
            ),
            toggleRow(
                id = "quote_cards_enabled",
                title = stringResource(R.string.settings_quote_cards_title),
                description = stringResource(R.string.settings_quote_cards_description),
                checked = state.quoteCardsEnabled,
                enabled = state.canToggleQuoteCardsEnabled,
                errorRes = R.string.settings_quote_cards_persist_failed
                    .takeIf { state.quoteCardsEnabledError },
                onCheckedChange = { onIntent(SettingsIntent.QuoteCardsEnabledChanged(it)) },
            ),
            // #1128 — explicit selector choice shared by topic and private-message editors.
            radioRow(
                id = "image_picker_photo",
                title = stringResource(R.string.settings_image_picker_photo),
                description = stringResource(R.string.settings_image_picker_photo_description),
                keywords = imagePickerKeywords(),
                selected = state.imagePickerMode == ImagePickerMode.PHOTO_PICKER,
                enabled = state.canChangeImagePickerMode,
                onSelect = { onIntent(SettingsIntent.SetImagePickerMode(ImagePickerMode.PHOTO_PICKER)) },
                groupTitle = stringResource(R.string.settings_image_picker_title),
            ),
            radioRow(
                id = "image_picker_photo_get_content",
                title = stringResource(R.string.settings_image_picker_photo_get_content),
                description = stringResource(R.string.settings_image_picker_photo_get_content_description),
                keywords = imagePickerKeywords() + "GET_CONTENT",
                selected = state.imagePickerMode == ImagePickerMode.PHOTO_PICKER_GET_CONTENT,
                enabled = state.canChangeImagePickerMode,
                onSelect = { onIntent(SettingsIntent.SetImagePickerMode(ImagePickerMode.PHOTO_PICKER_GET_CONTENT)) },
            ),
            radioRow(
                id = "image_picker_documents",
                title = stringResource(R.string.settings_image_picker_documents),
                description = stringResource(R.string.settings_image_picker_documents_description),
                keywords = imagePickerKeywords(),
                selected = state.imagePickerMode == ImagePickerMode.DOCUMENT_PICKER,
                enabled = state.canChangeImagePickerMode,
                onSelect = { onIntent(SettingsIntent.SetImagePickerMode(ImagePickerMode.DOCUMENT_PICKER)) },
                errorRes = R.string.settings_image_picker_persist_failed
                    .takeIf { state.imagePickerModeError },
            ),
            futureRow(
                id = "future_auto_signature",
                title = stringResource(R.string.settings_future_auto_signature),
            ),
            futureRow(
                id = "future_recent_smileys",
                title = stringResource(R.string.settings_future_recent_smileys),
            ),
            futureRow(
                id = "future_spell_check",
                title = stringResource(R.string.settings_future_spell_check),
            ),
            futureRow(
                id = "future_custom_bbcode_toolbar",
                title = stringResource(R.string.settings_future_custom_bbcode_toolbar),
            ),
        ),
    ),
    // Images (sub-page).
    SettingsCatalogueSection(
        id = "images",
        title = stringResource(R.string.settings_section_images),
        items = listOf(
            navRow(
                id = "images_nav",
                title = stringResource(R.string.settings_nav_images),
                description = stringResource(R.string.settings_nav_images_description),
                keywords = searchTerms(IMAGES_LABELS, IMAGES_SYNONYMS),
                onClick = onOpenImages,
            ),
            futureRow(
                id = "future_compress_upload",
                title = stringResource(R.string.settings_future_compress_upload),
            ),
            futureRow(
                id = "future_strip_exif",
                title = stringResource(R.string.settings_future_strip_exif),
            ),
            futureRow(
                id = "future_upload_wifi_only",
                title = stringResource(R.string.settings_future_upload_wifi_only),
            ),
        ),
    ),
    // Messages privés (inline toggle).
    SettingsCatalogueSection(
        id = "mp",
        title = stringResource(R.string.settings_section_mp),
        items = listOf(
            toggleRow(
                id = "mp_unread_badge",
                title = stringResource(R.string.settings_mp_unread_badge_title),
                description = stringResource(R.string.settings_mp_unread_badge_description),
                checked = state.mpUnreadBadge,
                enabled = state.canToggleMpUnreadBadge,
                errorRes = R.string.settings_mp_unread_badge_persist_failed.takeIf { state.mpUnreadBadgeError },
                onCheckedChange = { onIntent(SettingsIntent.MpUnreadBadgeChanged(it)) },
            ),
            privateMessageContentCacheRow(state = state, onIntent = onIntent),
            // #6, ADR-014 §4 — experimental opt-in for the MPStorage write-back. OFF by default ; the
            // description warns it is experimental (the write contract was never observed live).
            toggleRow(
                id = "sync_private_messages_write",
                title = stringResource(R.string.settings_mp_sync_write_title),
                description = stringResource(R.string.settings_mp_sync_write_description),
                checked = state.syncPrivateMessagesWriteEnabled,
                enabled = state.canToggleSyncPrivateMessagesWriteEnabled,
                errorRes = R.string.settings_mp_sync_write_persist_failed
                    .takeIf { state.syncPrivateMessagesWriteEnabledError },
                onCheckedChange = { onIntent(SettingsIntent.SyncPrivateMessagesWriteEnabledChanged(it)) },
            ),
            futureRow(
                id = "future_mp_push",
                title = stringResource(R.string.settings_future_mp_push),
            ),
            futureRow(
                id = "future_mp_preview",
                title = stringResource(R.string.settings_future_mp_preview),
            ),
            futureRow(
                id = "future_mp_read_receipt",
                title = stringResource(R.string.settings_future_mp_read_receipt),
            ),
        ),
    ),
    // Compte HFR (sub-page).
    SettingsCatalogueSection(
        id = "hfr_account",
        title = stringResource(R.string.settings_section_hfr_account),
        items = listOf(
            navRow(
                id = "account_nav",
                title = stringResource(R.string.settings_nav_account),
                description = stringResource(R.string.settings_nav_account_description),
                keywords = searchTerms(ACCOUNT_LABELS, ACCOUNT_SYNONYMS),
                onClick = onOpenAccountAbout,
            ),
            navRow(
                id = "diagnostics",
                title = stringResource(R.string.settings_about_diagnostics),
                description = stringResource(R.string.settings_about_diagnostics_description),
                keywords = DIAGNOSTICS_SYNONYMS,
                onClick = onOpenDiagnostics,
            ),
            sanctionsRow(isAuthenticated = isAuthenticated, onClick = onOpenSanctions),
            futureRow(
                id = "future_hfr_profile_settings",
                title = stringResource(R.string.settings_future_hfr_profile_settings),
                keywords = listOf(stringResource(R.string.settings_future_hfr_profile)),
            ),
            futureRow(
                id = "future_multi_account",
                title = stringResource(R.string.settings_future_multi_account),
            ),
            futureRow(
                id = "future_auto_logout",
                title = stringResource(R.string.settings_future_auto_logout),
            ),
        ),
    ),
    // Notifications (future category, all rows disabled — searchable). Draft §10.
    SettingsCatalogueSection(
        id = "notifications",
        title = stringResource(R.string.settings_section_notifications),
        items = listOf(
            futureRow(
                id = "future_notif_push",
                title = stringResource(R.string.settings_future_notif_push),
            ),
            futureRow(
                id = "future_notif_mp",
                title = stringResource(R.string.settings_future_notif_mp),
            ),
            futureRow(
                id = "future_notif_mentions",
                title = stringResource(R.string.settings_future_notif_mentions),
            ),
            futureRow(
                id = "future_notif_polling",
                title = stringResource(R.string.settings_future_notif_polling),
            ),
            futureRow(
                id = "future_notif_dnd",
                title = stringResource(R.string.settings_future_notif_dnd),
            ),
            futureRow(
                id = "future_notif_sound_vibration",
                title = stringResource(R.string.settings_future_notif_sound_vibration),
            ),
        ),
    ),
    // Accessibilité (future category, all rows disabled — searchable). Draft §11.
    SettingsCatalogueSection(
        id = "accessibility",
        title = stringResource(R.string.settings_section_accessibility),
        items = listOf(
            futureRow(
                id = "future_a11y_force_system_text",
                title = stringResource(R.string.settings_future_a11y_force_system_text),
            ),
            futureRow(
                id = "future_a11y_high_contrast",
                title = stringResource(R.string.settings_future_a11y_high_contrast),
            ),
            futureRow(
                id = "future_a11y_reduce_motion",
                title = stringResource(R.string.settings_future_a11y_reduce_motion),
            ),
            futureRow(
                id = "future_a11y_timezone",
                title = stringResource(R.string.settings_future_a11y_timezone),
            ),
            futureRow(
                id = "future_a11y_language",
                title = stringResource(R.string.settings_future_a11y_language),
            ),
        ),
    ),
    // Extensions et filtrage (future category, all rows disabled — searchable). Draft §12.
    SettingsCatalogueSection(
        id = "extensions",
        title = stringResource(R.string.settings_section_extensions),
        items = listOf(
            futureRow(
                id = "future_ext_keyword_filters",
                title = stringResource(R.string.settings_future_ext_keyword_filters),
            ),
            futureRow(
                id = "future_ext_color_tag",
                title = stringResource(R.string.settings_future_ext_color_tag),
            ),
            futureRow(
                id = "future_ext_qualitay",
                title = stringResource(R.string.settings_future_ext_qualitay),
            ),
            futureRow(
                id = "future_ext_redflag",
                title = stringResource(R.string.settings_future_ext_redflag),
            ),
            futureRow(
                id = "future_ext_community",
                title = stringResource(R.string.settings_future_ext_community),
            ),
        ),
    ),
)

@Composable
private fun sanctionsRow(isAuthenticated: Boolean, onClick: () -> Unit): SettingsCatalogueRow = SettingsCatalogueRow(
    searchable = SettingsSearchableItem(
        id = "sanctions",
        title = stringResource(R.string.sanctions_title),
        description = stringResource(sanctionsDescriptionRes(isAuthenticated)),
        keywords = listOf("historique", "sanction", "TT", "ban", "modération", "compte HFR"),
        enabled = isAuthenticated,
    ),
    render = { SanctionsSettingsItem(isAuthenticated = isAuthenticated, onClick = onClick) },
)

/** A navigation row (chevron trailing) — opaque to search via [keywords]. */
private fun navRow(
    id: String,
    title: String,
    description: String,
    keywords: List<String>,
    onClick: () -> Unit,
): SettingsCatalogueRow = SettingsCatalogueRow(
    searchable = SettingsSearchableItem(id = id, title = title, description = description, keywords = keywords),
    render = {
        RedfaceSettingsListItem(
            title = title,
            description = description,
            onClick = onClick,
            trailingContent = { ChevronTrailing() },
        )
    },
)

/** An inert informational row, kept searchable like the surrounding navigation and toggle rows. */
private fun plainRow(
    id: String,
    title: String,
    description: String,
): SettingsCatalogueRow = SettingsCatalogueRow(
    searchable = SettingsSearchableItem(id = id, title = title, description = description),
    render = {
        RedfaceSettingsListItem(title = title, description = description)
    },
)

/** A toggle row (trailing `Switch`) with an optional inline persist-error message below it. */
@Suppress("LongParameterList") // row descriptor: id + title/description + checked/enabled/error + callback.
private fun toggleRow(
    id: String,
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    errorRes: Int?,
    onCheckedChange: (Boolean) -> Unit,
    keywords: List<String> = emptyList(),
): SettingsCatalogueRow = SettingsCatalogueRow(
    searchable = SettingsSearchableItem(id = id, title = title, description = description, keywords = keywords),
    render = {
        Column(modifier = Modifier.fillMaxWidth()) {
            RedfaceSettingsListItem(
                title = title,
                description = description,
                enabled = enabled,
                trailingContent = {
                    Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
                },
            )
            if (errorRes != null) {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    PreferencePersistError(errorRes)
                }
            }
        }
    },
)

/** Global MP-content opt-in, with a destructive OFF confirmation and durable purge retry. */
@Composable
private fun privateMessageContentCacheRow(
    state: SettingsState,
    onIntent: (SettingsIntent) -> Unit,
): SettingsCatalogueRow {
    val title = stringResource(R.string.settings_mp_content_cache_title)
    val description = stringResource(R.string.settings_mp_content_cache_description)
    val purgeError = stringResource(R.string.settings_mp_content_cache_purge_failed)
    val retryLabel = stringResource(R.string.settings_mp_content_cache_retry)
    val confirmTitle = stringResource(R.string.settings_mp_content_cache_disable_title)
    val confirmBody = stringResource(R.string.settings_mp_content_cache_disable_body)
    val confirmAction = stringResource(R.string.settings_mp_content_cache_disable_action)
    val confirmCancel = stringResource(R.string.settings_mp_content_cache_disable_cancel)
    return SettingsCatalogueRow(
        searchable = SettingsSearchableItem(
            id = "private_message_content_cache",
            title = title,
            description = description,
            keywords = listOf("cache", "disque", "Room", "tous les comptes", "hors ligne"),
        ),
        render = {
            Column(modifier = Modifier.fillMaxWidth()) {
                RedfaceSettingsListItem(
                    title = title,
                    description = description,
                    trailingContent = {
                        Switch(
                            checked = state.privateMessageContentCacheEnabled,
                            enabled = state.canTogglePrivateMessageContentCache,
                            onCheckedChange = {
                                onIntent(SettingsIntent.PrivateMessageContentCacheChanged(it))
                            },
                            modifier = Modifier.semantics {
                                contentDescription = "$title. $description"
                            },
                        )
                    },
                )
                if (state.privateMessageContentCachePersistError) {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        PreferencePersistError(R.string.settings_mp_content_cache_persist_failed)
                    }
                }
                if (state.privateMessageContentCachePurgeError) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            text = purgeError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(
                            onClick = { onIntent(SettingsIntent.RetryPrivateMessageContentCachePurge) },
                            enabled = state.canRetryPrivateMessageContentCachePurge,
                        ) {
                            Text(retryLabel)
                        }
                    }
                }
            }
            if (state.showDisablePrivateMessageContentCacheConfirm) {
                AlertDialog(
                    onDismissRequest = {
                        onIntent(SettingsIntent.DisablePrivateMessageContentCacheDismissed)
                    },
                    title = { Text(confirmTitle) },
                    text = { Text(confirmBody) },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                onIntent(SettingsIntent.DisablePrivateMessageContentCacheConfirmed)
                            },
                        ) {
                            Text(confirmAction)
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                onIntent(SettingsIntent.DisablePrivateMessageContentCacheDismissed)
                            },
                        ) {
                            Text(confirmCancel)
                        }
                    },
                )
            }
        },
    )
}

/** Same conditions as the colours page: a result must never lead to a control that is not there. */
@Composable
private fun colorsSearchTerms(today: LocalDate): List<String> {
    val hasSystemColors = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val isChristmas = isChristmasSeason(today)
    return searchTerms(
        labels = COLORS_LABELS +
            listOf(R.string.settings_colors_system_title).filter { hasSystemColors } +
            listOf(R.string.settings_colors_christmas_title).filter { isChristmas },
        synonyms = COLORS_SYNONYMS +
            listOf("Material You").filter { hasSystemColors } +
            listOf("vert sapin").filter { isChristmas },
    )
}

/** #1128 — all three selector rows remain discoverable through the same search terms. */
@Composable
private fun imagePickerKeywords(): List<String> = listOf(
    stringResource(R.string.settings_image_picker_title),
    stringResource(R.string.settings_image_picker_keyword_photos),
    stringResource(R.string.settings_image_picker_keyword_browse),
    stringResource(R.string.settings_image_picker_keyword_explorer),
    stringResource(R.string.settings_image_picker_keyword_files),
    stringResource(R.string.settings_image_picker_keyword_upload),
    stringResource(R.string.settings_image_picker_keyword_image),
)

/**
 * One option of a single-choice radio group (#806 writing surface) : a leading M3 [RadioButton] with
 * the whole row selectable (`Role.RadioButton` semantics — the radio is not a separate touch target,
 * so its own `onClick` is `null`). Each option is its own catalogue row so it stays individually
 * searchable ; the group is the set of rows firing the same intent family. [groupTitle] renders a
 * small header above the FIRST row of the group ; [errorRes] renders the group's shared persist
 * error under the LAST row.
 */
@Suppress("LongParameterList") // row descriptor: id + texts + keywords + selection + slots + callback.
private fun radioRow(
    id: String,
    title: String,
    description: String,
    keywords: List<String>,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    groupTitle: String? = null,
    errorRes: Int? = null,
): SettingsCatalogueRow = SettingsCatalogueRow(
    searchable = SettingsSearchableItem(id = id, title = title, description = description, keywords = keywords),
    render = {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (groupTitle != null) {
                Text(
                    text = groupTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                )
            }
            RedfaceSettingsListItem(
                title = title,
                description = description,
                enabled = enabled,
                modifier = Modifier.selectable(
                    selected = selected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = onSelect,
                ),
                leadingContent = {
                    RadioButton(selected = selected, onClick = null, enabled = enabled)
                },
            )
            if (errorRes != null) {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    PreferencePersistError(errorRes)
                }
            }
        }
    },
)

/**
 * A planned (not-yet-shipped) row: disabled but still searchable (`enabled = false`), carrying a small
 * « À venir » badge in its trailing slot to make the planned status explicit (cf. [FutureBadge]).
 */
private fun futureRow(
    id: String,
    title: String,
    keywords: List<String> = emptyList(),
): SettingsCatalogueRow = SettingsCatalogueRow(
    searchable = SettingsSearchableItem(id = id, title = title, keywords = keywords, enabled = false),
    render = {
        RedfaceSettingsListItem(
            title = title,
            enabled = false,
            trailingContent = { FutureBadge() },
        )
    },
)

/**
 * The « À venir » pill shown in the trailing slot of a [futureRow]: a sober tonal `Surface` (rounded,
 * `secondaryContainer`) wrapping a `labelSmall` label. Signals the planned status without competing
 * with the disabled (greyed) row text.
 */
@Composable
private fun FutureBadge() {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = stringResource(R.string.settings_future_badge),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

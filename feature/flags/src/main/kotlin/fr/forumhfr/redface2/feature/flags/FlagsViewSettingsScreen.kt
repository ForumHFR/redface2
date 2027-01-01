package fr.forumhfr.redface2.feature.flags

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.forumhfr.redface2.core.ui.theme.SeasonalTopBar
import fr.forumhfr.redface2.core.ui.theme.seasonalTopAppBarColors

/**
 * Réglages › Drapeaux › Affichage des drapeaux: the controls of the quick sheet, reachable without
 * a session and from the DT tab, where the sheet is not offered.
 */
@Composable
fun FlagsViewSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    topBarActions: @Composable (() -> Unit)? = null,
    viewModel: FlagsViewSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shown = state.values?.tab ?: FlagTab.Cyan
    FlagsViewSettingsPage(
        state = state,
        actions = remember(viewModel, shown) { viewModel.actionsFor(shown) },
        onTabChange = viewModel::selectTab,
        onBack = onBack,
        modifier = modifier,
        topBarActions = topBarActions,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongParameterList") // State-hoisted Composable: each callback has a distinct call site.
internal fun FlagsViewSettingsPage(
    state: FlagsViewSettingsUiState,
    actions: FlagsViewSettingsActions,
    onTabChange: (FlagTab) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    topBarActions: @Composable (() -> Unit)? = null,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SeasonalTopBar {
                TopAppBar(
                    colors = seasonalTopAppBarColors(),
                    title = { Text(stringResource(R.string.flags_view_settings_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                painter = painterResource(fr.forumhfr.redface2.core.ui.R.drawable.ic_arrow_back),
                                contentDescription = stringResource(R.string.flags_view_settings_back),
                            )
                        }
                    },
                    actions = { topBarActions?.invoke() },
                )
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            // Out of the scrolled content: the control that failed can be at the bottom of the page.
            if (state.saveFailed) {
                Text(
                    text = stringResource(R.string.flags_view_settings_save_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                // Nothing until the stored values are read: a switch must not flash its default.
                state.values?.let { values ->
                    FlagsViewSettingsContent(values = values, actions = actions, onTabChange = onTabChange)
                }
            }
        }
    }
}

/** What the search of Réglages must answer with this page. `FlagsViewSettingsContentTest` keeps it complete. */
@Composable
fun flagsViewSettingsSearchTerms(): List<String> =
    VIEW_SETTINGS_SYNONYMS + VIEW_SETTINGS_LABELS.map { stringResource(it) }

private val VIEW_SETTINGS_SYNONYMS = listOf(
    "gras",
    "graisse",
    "police",
    "taille",
    "forum",
    "aperçu",
    "drapal",
    "estomper",
    "+lus",
    "avatar",
    "pastille",
    "œil",
    "regroupement",
    "feuille",
    // Former names.
    "Non-lus en gras",
    "masquer les catégories sans non-lu",
    "réglages différents par onglet",
)

private val VIEW_SETTINGS_LABELS = listOf(
    R.string.flags_view_settings_filter_section,
    R.string.flags_view_settings_tab_title,
    R.string.flags_tab_my_topics,
    R.string.flags_tab_read_only,
    R.string.flags_tab_favorite,
    R.string.flags_view_settings_unread_only_title,
    R.string.flags_view_settings_per_tab_title,
    R.string.flags_view_settings_group_title,
    R.string.flags_view_settings_hide_read_title,
    R.string.flags_view_settings_list_section,
    R.string.flags_view_settings_text_style_title,
    R.string.flags_view_settings_text_style_standard,
    R.string.flags_view_settings_text_style_prominent,
    R.string.flags_view_settings_text_style_redface1,
    R.string.flags_view_settings_unread_titles_title,
    R.string.flags_view_settings_unread_titles_normal,
    R.string.flags_view_settings_unread_titles_medium,
    R.string.flags_view_settings_unread_titles_bold,
    R.string.flags_view_settings_marker_title,
    R.string.flags_view_settings_marker_stripe,
    R.string.flags_view_settings_marker_pastille,
    R.string.flags_view_settings_marker_dot,
    R.string.flags_view_settings_marker_border_title,
    R.string.flags_view_settings_single_line_title_title,
    R.string.flags_view_settings_band_title,
    R.string.flags_view_settings_band_minimal,
    R.string.flags_view_settings_band_soft,
    R.string.flags_view_settings_band_accent,
    R.string.flags_view_settings_band_bullet,
    R.string.flags_view_settings_top_bar_section,
    R.string.flags_view_settings_glyph_title,
    R.string.flags_view_settings_glyph_flag,
    R.string.flags_view_settings_glyph_dot,
    R.string.flags_view_settings_pluslus_title,
    R.string.flags_view_settings_pluslus_ring,
    R.string.flags_view_settings_pluslus_eye,
    R.string.flags_view_settings_loading_bar_title,
    R.string.flags_view_settings_avatar_section,
    R.string.flags_view_settings_avatar_border_title,
)

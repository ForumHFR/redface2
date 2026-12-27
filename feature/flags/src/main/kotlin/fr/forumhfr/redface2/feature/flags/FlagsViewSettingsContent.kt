package fr.forumhfr.redface2.feature.flags

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.AvatarAppearance
import fr.forumhfr.redface2.core.domain.preferences.CategoryBandStyle
import fr.forumhfr.redface2.core.domain.preferences.FlagGlyphStyle
import fr.forumhfr.redface2.core.domain.preferences.FlagsViewSettings
import fr.forumhfr.redface2.core.domain.preferences.MarkerStyle
import fr.forumhfr.redface2.core.domain.preferences.PlusLusIndicatorStyle
import fr.forumhfr.redface2.core.ui.settings.RedfaceSettingsChoice
import fr.forumhfr.redface2.core.ui.settings.RedfaceSettingsChoiceGroup
import kotlinx.coroutines.launch

/** What the Drapeaux display settings show, whichever screen shows them. */
internal data class FlagsViewSettingsValues(
    /** The tab whose own values are shown: the current one in the quick sheet, a picked one in Settings. */
    val tab: FlagTab,
    val settings: FlagsViewSettings,
    val perTabOverride: Boolean,
    val avatarAppearance: AvatarAppearance,
)

/** Writes of the Drapeaux display settings, one per control. */
internal data class FlagsViewSettingsActions(
    val onPerTabOverrideChange: (Boolean) -> Unit,
    val onGroupByCategoryChange: (Boolean) -> Unit,
    val onHideReadCategoriesChange: (Boolean) -> Unit,
    val onUnreadOnlyChange: (Boolean) -> Unit,
    val onMarkerStyleChange: (MarkerStyle) -> Unit,
    val onMarkerBorderChange: (Boolean) -> Unit,
    val onSingleLineTitleChange: (Boolean) -> Unit,
    val onUnreadBoldChange: (Boolean) -> Unit,
    val onCategoryBandStyleChange: (CategoryBandStyle) -> Unit,
    val onPlusLusIndicatorStyleChange: (PlusLusIndicatorStyle) -> Unit,
    val onGlyphStyleChange: (FlagGlyphStyle) -> Unit,
    val onShowLoadingBarChange: (Boolean) -> Unit,
    val onAvatarBorderChange: (Boolean) -> Unit,
)

/**
 * Quick access to the display settings from the Drapeaux screen (#309, #603 PR6). It stays open so
 * the list re-renders live underneath.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FlagsViewSettingsSheet(
    values: FlagsViewSettingsValues,
    actions: FlagsViewSettingsActions,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        // #673 — scrollable: the content is taller than a short screen.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.flags_view_settings_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlagsViewSettingsContent(values = values, actions = actions)
            TextButton(
                // Animate the sheet out before removing it from composition; swipe and scrim
                // dismissals already do.
                onClick = {
                    scope.launch { sheetState.hide() }.invokeOnCompletion {
                        if (!sheetState.isVisible) onDismiss()
                    }
                },
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(R.string.flags_view_settings_done))
            }
        }
    }
}

/**
 * The controls themselves, shared by the quick sheet and by Réglages › Drapeaux so that neither can
 * offer a setting the other lacks. Grouped by reach: the tab's own values, the list, the top bar,
 * then the account avatar of every screen.
 *
 * [onTabChange] is given when the screen has no current tab: it adds the choice of the tab to set.
 */
@Composable
internal fun FlagsViewSettingsContent(
    values: FlagsViewSettingsValues,
    actions: FlagsViewSettingsActions,
    modifier: Modifier = Modifier,
    onTabChange: ((FlagTab) -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FilterAndGroupingSettings(values, actions, onTabChange)
        HorizontalDivider()
        ListAppearanceSettings(values.settings, actions)
        HorizontalDivider()
        TopBarSettings(values.settings, actions)
        HorizontalDivider()
        SettingsHeading(stringResource(R.string.flags_view_settings_avatar_section))
        ViewSettingsSwitchRow(
            title = stringResource(R.string.flags_view_settings_avatar_border_title),
            description = stringResource(R.string.flags_view_settings_avatar_border_description),
            checked = values.avatarAppearance.border,
            onCheckedChange = actions.onAvatarBorderChange,
        )
    }
}

@Composable
private fun FilterAndGroupingSettings(
    values: FlagsViewSettingsValues,
    actions: FlagsViewSettingsActions,
    onTabChange: ((FlagTab) -> Unit)?,
) {
    val tabName = stringResource(viewSettingsTabLabel(values.tab))
    SettingsHeading(stringResource(R.string.flags_view_settings_filter_section))
    if (onTabChange != null) {
        ChoiceSetting(
            title = stringResource(R.string.flags_view_settings_tab_title),
            description = null,
            options = SETTABLE_TABS.map { RedfaceSettingsChoice(it, stringResource(viewSettingsTabLabel(it))) },
            selected = values.tab,
            onSelected = onTabChange,
        )
    }
    // #317 — always the tab's own value. Super has no unread filter to flip.
    val hasUnreadFilter = values.tab.flagType != null
    ViewSettingsSwitchRow(
        title = stringResource(R.string.flags_view_settings_unread_only_title),
        description = if (hasUnreadFilter) {
            stringResource(R.string.flags_view_settings_unread_only_description, tabName)
        } else {
            stringResource(R.string.flags_view_settings_unread_only_unavailable, tabName)
        },
        checked = values.settings.unreadOnly,
        enabled = hasUnreadFilter,
        onCheckedChange = actions.onUnreadOnlyChange,
    )
    ViewSettingsSwitchRow(
        title = stringResource(R.string.flags_view_settings_per_tab_title),
        description = when {
            !values.perTabOverride -> stringResource(R.string.flags_view_settings_scope_common)
            hasUnreadFilter -> stringResource(R.string.flags_view_settings_scope_tab, tabName)
            else -> stringResource(R.string.flags_view_settings_scope_super, tabName)
        },
        checked = values.perTabOverride,
        onCheckedChange = actions.onPerTabOverrideChange,
    )
    ViewSettingsSwitchRow(
        title = stringResource(R.string.flags_view_settings_group_title),
        description = stringResource(R.string.flags_view_settings_group_description),
        checked = values.settings.groupByCategory,
        onCheckedChange = actions.onGroupByCategoryChange,
    )
    ViewSettingsSwitchRow(
        title = stringResource(R.string.flags_view_settings_hide_read_title),
        description = if (hasUnreadFilter) {
            stringResource(R.string.flags_view_settings_hide_read_description)
        } else {
            stringResource(R.string.flags_view_settings_hide_read_super, tabName)
        },
        checked = values.settings.hideReadCategories,
        // The flat list has no category to hide.
        enabled = values.settings.groupByCategory,
        onCheckedChange = actions.onHideReadCategoriesChange,
    )
}

@Composable
private fun ListAppearanceSettings(settings: FlagsViewSettings, actions: FlagsViewSettingsActions) {
    SettingsHeading(
        stringResource(R.string.flags_view_settings_list_section),
        stringResource(R.string.flags_view_settings_list_section_description),
    )
    ChoiceSetting(
        title = stringResource(R.string.flags_view_settings_marker_title),
        description = stringResource(R.string.flags_view_settings_marker_description),
        options = listOf(
            RedfaceSettingsChoice(MarkerStyle.STRIPE, stringResource(R.string.flags_view_settings_marker_stripe)),
            RedfaceSettingsChoice(MarkerStyle.PASTILLE, stringResource(R.string.flags_view_settings_marker_pastille)),
            RedfaceSettingsChoice(MarkerStyle.DOT, stringResource(R.string.flags_view_settings_marker_dot)),
        ),
        selected = settings.markerStyle,
        onSelected = actions.onMarkerStyleChange,
    )
    ViewSettingsSwitchRow(
        title = stringResource(R.string.flags_view_settings_marker_border_title),
        description = stringResource(R.string.flags_view_settings_marker_border_description),
        checked = settings.markerBorder,
        onCheckedChange = actions.onMarkerBorderChange,
    )
    ViewSettingsSwitchRow(
        title = stringResource(R.string.flags_view_settings_single_line_title_title),
        description = stringResource(R.string.flags_view_settings_single_line_title_description),
        checked = settings.singleLineTitle,
        onCheckedChange = actions.onSingleLineTitleChange,
    )
    ViewSettingsSwitchRow(
        title = stringResource(R.string.flags_view_settings_unread_bold_title),
        description = stringResource(R.string.flags_view_settings_unread_bold_description),
        checked = settings.unreadBold,
        onCheckedChange = actions.onUnreadBoldChange,
    )
    ChoiceSetting(
        title = stringResource(R.string.flags_view_settings_band_title),
        description = stringResource(R.string.flags_view_settings_band_description),
        options = listOf(
            RedfaceSettingsChoice(
                CategoryBandStyle.MINIMAL,
                stringResource(R.string.flags_view_settings_band_minimal),
            ),
            RedfaceSettingsChoice(CategoryBandStyle.SOFT, stringResource(R.string.flags_view_settings_band_soft)),
            RedfaceSettingsChoice(CategoryBandStyle.ACCENT, stringResource(R.string.flags_view_settings_band_accent)),
            RedfaceSettingsChoice(CategoryBandStyle.BULLET, stringResource(R.string.flags_view_settings_band_bullet)),
        ),
        selected = settings.categoryBandStyle,
        onSelected = actions.onCategoryBandStyleChange,
        // Only the grouped list has bands.
        enabled = settings.groupByCategory,
    )
}

@Composable
private fun TopBarSettings(settings: FlagsViewSettings, actions: FlagsViewSettingsActions) {
    SettingsHeading(stringResource(R.string.flags_view_settings_top_bar_section))
    ChoiceSetting(
        title = stringResource(R.string.flags_view_settings_glyph_title),
        description = stringResource(R.string.flags_view_settings_glyph_description),
        options = listOf(
            RedfaceSettingsChoice(FlagGlyphStyle.Flag, stringResource(R.string.flags_view_settings_glyph_flag)),
            RedfaceSettingsChoice(FlagGlyphStyle.Dot, stringResource(R.string.flags_view_settings_glyph_dot)),
        ),
        selected = settings.flagGlyphStyle,
        onSelected = actions.onGlyphStyleChange,
    )
    ChoiceSetting(
        title = stringResource(R.string.flags_view_settings_pluslus_title),
        description = stringResource(R.string.flags_view_settings_pluslus_description),
        options = listOf(
            RedfaceSettingsChoice(
                PlusLusIndicatorStyle.Ring,
                stringResource(R.string.flags_view_settings_pluslus_ring),
            ),
            RedfaceSettingsChoice(PlusLusIndicatorStyle.Eye, stringResource(R.string.flags_view_settings_pluslus_eye)),
        ),
        selected = settings.plusLusIndicatorStyle,
        onSelected = actions.onPlusLusIndicatorStyleChange,
    )
    ViewSettingsSwitchRow(
        title = stringResource(R.string.flags_view_settings_loading_bar_title),
        description = stringResource(R.string.flags_view_settings_loading_bar_description),
        checked = settings.showLoadingBar,
        onCheckedChange = actions.onShowLoadingBarChange,
    )
}

/** The tabs that own a filter and a grouping. Super and DT have none. */
private val SETTABLE_TABS = listOf(FlagTab.Cyan, FlagTab.Red, FlagTab.Favorite)

private fun viewSettingsTabLabel(tab: FlagTab): Int =
    if (tab == FlagTab.Red) R.string.flags_tab_read_only else flagTabLabel(tab)

@Composable
private fun SettingsHeading(title: String, description: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        if (description != null) SettingDescription(description)
    }
}

@Composable
private fun SettingLabel(title: String, description: String?, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (description != null) SettingDescription(description)
    }
}

@Composable
private fun SettingDescription(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
@Suppress("LongParameterList") // Mirrors RedfaceSettingsChoiceGroup, plus its label.
private fun <T> ChoiceSetting(
    title: String,
    description: String?,
    options: List<RedfaceSettingsChoice<T>>,
    selected: T,
    onSelected: (T) -> Unit,
    enabled: Boolean = true,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingLabel(title, description)
        RedfaceSettingsChoiceGroup(
            options = options,
            selected = selected,
            onSelected = onSelected,
            enabled = enabled,
        )
    }
}

/** The whole row is the switch: one target, announced with its name. */
@Composable
private fun ViewSettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingLabel(
            title = title,
            description = description,
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp),
        )
        Switch(checked = checked, enabled = enabled, onCheckedChange = null)
    }
}

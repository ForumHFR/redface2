package fr.forumhfr.redface2.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.forumhfr.redface2.core.domain.preferences.DisplayDensity
import fr.forumhfr.redface2.core.domain.preferences.FontScalePreference
import fr.forumhfr.redface2.core.domain.preferences.ImmersiveNavBarReveal
import fr.forumhfr.redface2.core.domain.preferences.NeighbourImagePreload
import fr.forumhfr.redface2.core.domain.preferences.PostImageCorners
import fr.forumhfr.redface2.core.domain.preferences.PostImageMaxWidth
import fr.forumhfr.redface2.core.domain.preferences.PostLineSpacing
import fr.forumhfr.redface2.core.domain.preferences.SmileyPickerDecoration
import fr.forumhfr.redface2.core.domain.preferences.ThemeMode
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.ui.post.PostCardShell
import fr.forumhfr.redface2.core.ui.post.PostRenderer
import fr.forumhfr.redface2.core.ui.settings.RedfaceSettingsChoice
import fr.forumhfr.redface2.core.ui.settings.RedfaceSettingsChoiceGroup
import fr.forumhfr.redface2.core.ui.settings.RedfaceSettingsListItem
import fr.forumhfr.redface2.core.ui.theme.LocalDisplayMetrics
import fr.forumhfr.redface2.core.ui.theme.LocalPostLineSpacing

/**
 * #494 — « Affichage » sub-page. Extracts the theme mode (#286), the colours sub-page (#595), and
 * the reading presets (#287: density + font scale) from the former root catalogue, using the shared
 * [RedfaceSettingsChoiceGroup]. Binds its own [SettingsViewModel] instance (DataStore source of truth
 * — same trade-off as `SettingsProxyScreen`).
 */
@Suppress("LongParameterList") // One lambda per navigation target plus the usual Composable seams.
@Composable
fun SettingsDisplayScreen(
    onBack: () -> Unit,
    onOpenColors: () -> Unit = {},
    onOpenAppIcon: () -> Unit = {},
    modifier: Modifier = Modifier,
    topBarActions: @Composable (() -> Unit)? = null,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val themeOptions = listOf(
        RedfaceSettingsChoice(ThemeMode.LIGHT, stringResource(R.string.settings_theme_light)),
        RedfaceSettingsChoice(ThemeMode.SYSTEM, stringResource(R.string.settings_theme_system)),
        RedfaceSettingsChoice(ThemeMode.DARK, stringResource(R.string.settings_theme_dark)),
    )
    val densityOptions = listOf(
        RedfaceSettingsChoice(DisplayDensity.COMFORT, stringResource(R.string.settings_display_density_comfort)),
        RedfaceSettingsChoice(DisplayDensity.COMPACT, stringResource(R.string.settings_display_density_compact)),
    )
    val fontScaleOptions = listOf(
        RedfaceSettingsChoice(FontScalePreference.S, stringResource(R.string.settings_display_font_scale_small)),
        RedfaceSettingsChoice(FontScalePreference.M, stringResource(R.string.settings_display_font_scale_medium)),
        RedfaceSettingsChoice(FontScalePreference.L, stringResource(R.string.settings_display_font_scale_large)),
    )
    // #518 follow-up — immersive nav-bar reveal behaviours.
    val navBarRevealOptions = listOf(
        RedfaceSettingsChoice(
            ImmersiveNavBarReveal.MANUAL,
            stringResource(R.string.settings_display_nav_bar_reveal_manual),
        ),
        RedfaceSettingsChoice(
            ImmersiveNavBarReveal.AT_BOTTOM,
            stringResource(R.string.settings_display_nav_bar_reveal_at_bottom),
        ),
        RedfaceSettingsChoice(
            ImmersiveNavBarReveal.ON_SCROLL_UP,
            stringResource(R.string.settings_display_nav_bar_reveal_on_scroll_up),
        ),
    )
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SettingsSubPageTopBar(
                title = stringResource(R.string.settings_nav_display),
                onBack = onBack,
                topBarActions = topBarActions,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Theme (#286).
            Text(
                text = stringResource(R.string.settings_theme_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.settings_theme_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            RedfaceSettingsChoiceGroup(
                options = themeOptions,
                selected = state.themeMode,
                onSelected = { viewModel.submit(SettingsIntent.ThemeModeChanged(it)) },
                enabled = state.canChangeThemeMode,
            )
            if (state.themeModeError) {
                PreferencePersistError(R.string.settings_theme_persist_failed)
            }
            RedfaceSettingsListItem(
                title = stringResource(R.string.settings_nav_colors),
                description = stringResource(R.string.settings_nav_colors_description),
                onClick = onOpenColors,
                trailingContent = { ChevronTrailing() },
            )

            RedfaceSettingsListItem(
                title = stringResource(R.string.settings_display_launcher_icon_title),
                description = stringResource(launcherIconNameRes(state.appLauncherIcon)),
                onClick = onOpenAppIcon,
                trailingContent = { ChevronTrailing() },
            )

            // Reading presets (#287).
            Text(
                text = stringResource(R.string.settings_display_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.settings_display_density_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            RedfaceSettingsChoiceGroup(
                options = densityOptions,
                selected = state.displayDensity,
                onSelected = { viewModel.submit(SettingsIntent.DisplayDensityChanged(it)) },
                enabled = state.canChangeDisplayDensity,
            )
            if (state.displayDensityError) {
                PreferencePersistError(R.string.settings_display_density_persist_failed)
            }
            Text(
                text = stringResource(R.string.settings_display_font_scale_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            RedfaceSettingsChoiceGroup(
                options = fontScaleOptions,
                selected = state.fontScale,
                onSelected = { viewModel.submit(SettingsIntent.FontScaleChanged(it)) },
                enabled = state.canChangeFontScale,
            )
            if (state.fontScaleError) {
                PreferencePersistError(R.string.settings_display_font_scale_persist_failed)
            }

            PostLineSpacingSetting(state) {
                viewModel.submit(SettingsIntent.PostLineSpacingChanged(it))
            }

            PostActionsSettings(state, viewModel::submit)

            PostImageMaxWidthSetting(
                selected = state.postImageMaxWidth,
                enabled = state.canChangePostImageMaxWidth,
                error = state.postImageMaxWidthError,
                onSelected = { viewModel.submit(SettingsIntent.PostImageMaxWidthChanged(it)) },
            )

            PostImageCornersSetting(
                selected = state.postImageCorners,
                enabled = state.canChangePostImageCorners,
                error = state.postImageCornersError,
                onSelected = { viewModel.submit(SettingsIntent.PostImageCornersChanged(it)) },
            )

            NeighbourImagePreloadSetting(state) {
                viewModel.submit(SettingsIntent.NeighbourImagePreloadChanged(it))
            }

            SmileyPickerDecorationSetting(
                selected = state.smileyPickerDecoration,
                enabled = state.canChangeSmileyPickerDecoration,
                error = state.smileyPickerDecorationError,
                onSelected = { viewModel.submit(SettingsIntent.SmileyPickerDecorationChanged(it)) },
            )

            // Immersive full-screen (#518).
            Text(
                text = stringResource(R.string.settings_display_fullscreen_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            DisplayToggleRow(
                title = stringResource(R.string.settings_display_hide_nav_bar_title),
                description = stringResource(R.string.settings_display_hide_nav_bar_description),
                checked = state.hideSystemNavBar,
                enabled = state.canToggleHideSystemNavBar,
                onCheckedChange = { viewModel.submit(SettingsIntent.HideSystemNavBarChanged(it)) },
            )
            if (state.hideSystemNavBarError) {
                PreferencePersistError(R.string.settings_display_hide_nav_bar_persist_failed)
            }
            // #518 follow-up — sous-option du plein écran : le bouton retour flottant ne sert que
            // lorsque la barre système est masquée, donc la ligne reste désactivée tant que le
            // plein écran est off (en plus de sa propre garde d'écriture optimiste).
            DisplayToggleRow(
                title = stringResource(R.string.settings_display_immersive_back_button_title),
                description = stringResource(R.string.settings_display_immersive_back_button_description),
                checked = state.immersiveBackButton,
                enabled = state.hideSystemNavBar && state.canToggleImmersiveBackButton,
                onCheckedChange = { viewModel.submit(SettingsIntent.ImmersiveBackButtonChanged(it)) },
            )
            if (state.immersiveBackButtonError) {
                PreferencePersistError(R.string.settings_display_immersive_back_button_persist_failed)
            }
            // #518 follow-up — sous-option du plein écran : quand révéler la barre système masquée selon
            // le défilement. Désactivée tant que le plein écran est off (en plus de sa propre garde).
            Text(
                text = stringResource(R.string.settings_display_nav_bar_reveal_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            RedfaceSettingsChoiceGroup(
                options = navBarRevealOptions,
                selected = state.immersiveNavBarReveal,
                onSelected = { viewModel.submit(SettingsIntent.ImmersiveNavBarRevealChanged(it)) },
                enabled = state.hideSystemNavBar && state.canChangeImmersiveNavBarReveal,
            )
            if (state.immersiveNavBarRevealError) {
                PreferencePersistError(R.string.settings_display_nav_bar_reveal_persist_failed)
            }

            // #666 — bottom navigation bar labels. Extracted to keep SettingsDisplayScreen under
            // detekt's cyclomatic-complexity budget.
            NavBarLabelsSetting(
                checked = state.navBarLabels,
                enabled = state.canToggleNavBarLabels,
                error = state.navBarLabelsError,
                onCheckedChange = { viewModel.submit(SettingsIntent.NavBarLabelsChanged(it)) },
            )
        }
    }
}

/**
 * #666 — bottom navigation bar labels toggle. Extracted from [SettingsDisplayScreen] so the host stays
 * under detekt's cyclomatic-complexity budget; emits a section title, the toggle and the persist-error
 * line into the caller's Column.
 */
@Composable
private fun NavBarLabelsSetting(
    checked: Boolean,
    enabled: Boolean,
    error: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Text(
        text = stringResource(R.string.settings_display_nav_bar_section_title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    DisplayToggleRow(
        title = stringResource(R.string.settings_display_nav_bar_labels_title),
        description = stringResource(R.string.settings_display_nav_bar_labels_description),
        checked = checked,
        enabled = enabled,
        onCheckedChange = onCheckedChange,
    )
    if (error) {
        PreferencePersistError(R.string.settings_display_nav_bar_labels_persist_failed)
    }
}

@Composable
internal fun DisplayToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PostLineSpacingSetting(state: SettingsState, onSelected: (PostLineSpacing) -> Unit) {
    Text(
        text = stringResource(R.string.settings_post_line_spacing_title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = stringResource(R.string.settings_post_line_spacing_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    PostLineSpacingPreview(state.postLineSpacing)
    RedfaceSettingsChoiceGroup(
        options = listOf(
            RedfaceSettingsChoice(PostLineSpacing.TIGHT, stringResource(R.string.settings_post_line_spacing_tight)),
            RedfaceSettingsChoice(PostLineSpacing.NORMAL, stringResource(R.string.settings_post_line_spacing_normal)),
            RedfaceSettingsChoice(PostLineSpacing.AIRY, stringResource(R.string.settings_post_line_spacing_airy)),
        ),
        selected = state.postLineSpacing,
        onSelected = onSelected,
        enabled = state.canChangePostLineSpacing,
    )
    if (state.postLineSpacingError) {
        PreferencePersistError(R.string.settings_post_line_spacing_persist_failed)
    }
}

@Composable
private fun PostLineSpacingPreview(spacing: PostLineSpacing) {
    val text = stringResource(R.string.settings_post_line_spacing_preview_body)
    val description = stringResource(R.string.settings_post_line_spacing_preview_description, text)
    val content = remember(text) { PostContent(listOf(PostBlock.Paragraph(listOf(PostInline.Text(text))))) }
    val metrics = LocalDisplayMetrics.current
    PostCardShell(
        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
        header = {},
        body = {
            // The theme still carries the persisted value while the write is pending.
            CompositionLocalProvider(LocalPostLineSpacing provides spacing) {
                PostRenderer(
                    content = content,
                    modifier = Modifier.padding(horizontal = metrics.cardBodyHorizontal)
                        .padding(top = metrics.cardBodyTop, bottom = metrics.cardBodyBottom),
                )
            }
        },
    )
}

@Composable
private fun NeighbourImagePreloadSetting(state: SettingsState, onSelected: (NeighbourImagePreload) -> Unit) {
    Text(
        text = stringResource(R.string.settings_neighbour_images_title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = stringResource(R.string.settings_neighbour_images_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    RedfaceSettingsChoiceGroup(
        options = listOf(
            RedfaceSettingsChoice(
                NeighbourImagePreload.NEVER,
                stringResource(R.string.settings_neighbour_images_never),
            ),
            RedfaceSettingsChoice(
                NeighbourImagePreload.UNMETERED,
                stringResource(R.string.settings_neighbour_images_wifi),
            ),
            RedfaceSettingsChoice(
                NeighbourImagePreload.ALWAYS,
                stringResource(R.string.settings_neighbour_images_always),
            ),
        ),
        selected = state.neighbourImagePreload,
        enabled = !state.isUpdatingNeighbourImagePreload,
        onSelected = onSelected,
    )
    if (state.neighbourImagePreloadError) {
        PreferencePersistError(R.string.settings_neighbour_images_persist_failed)
    }
}

/**
 * #991 — largeur maximale fImage des images de contenu. Extrait pour garder l'écran hôte sous les
 * seuils de complexité et conserver ce levier indépendant de l'agrandissement GIF et du mode
 * pleine largeur des posts.
 */
@Composable
private fun PostImageMaxWidthSetting(
    selected: PostImageMaxWidth,
    enabled: Boolean,
    error: Boolean,
    onSelected: (PostImageMaxWidth) -> Unit,
) {
    val intro = stringResource(R.string.settings_img_width_intro_start) +
        " " +
        stringResource(R.string.settings_img_width_b)
    val options = listOf(
        RedfaceSettingsChoice(
            PostImageMaxWidth.P90,
            stringResource(R.string.settings_display_post_image_max_width_90),
        ),
        RedfaceSettingsChoice(
            PostImageMaxWidth.P95,
            stringResource(R.string.settings_display_post_image_max_width_95),
        ),
        RedfaceSettingsChoice(
            PostImageMaxWidth.P99,
            stringResource(R.string.settings_display_post_image_max_width_99),
        ),
        RedfaceSettingsChoice(
            PostImageMaxWidth.P100,
            stringResource(R.string.settings_display_post_image_max_width_100),
        ),
    )
    Text(
        text = stringResource(R.string.settings_display_post_image_max_width_title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = intro,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    RedfaceSettingsChoiceGroup(
        options = options,
        selected = selected,
        onSelected = onSelected,
        enabled = enabled,
    )
    if (error) {
        PreferencePersistError(R.string.settings_img_width_persist_failed)
    }
}

/** #985 — rayon des coins des images de contenu, juste sous leur largeur maximale. */
@Composable
private fun PostImageCornersSetting(
    selected: PostImageCorners,
    enabled: Boolean,
    error: Boolean,
    onSelected: (PostImageCorners) -> Unit,
) {
    val options = listOf(
        RedfaceSettingsChoice(
            PostImageCorners.ROUNDED,
            stringResource(R.string.settings_display_post_image_corners_rounded),
        ),
        RedfaceSettingsChoice(
            PostImageCorners.SOFT,
            stringResource(R.string.settings_display_post_image_corners_soft),
        ),
        RedfaceSettingsChoice(
            PostImageCorners.SQUARE,
            stringResource(R.string.settings_display_post_image_corners_square),
        ),
    )
    Text(
        text = stringResource(R.string.settings_display_post_image_corners_title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = stringResource(R.string.settings_display_post_image_corners_intro),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    RedfaceSettingsChoiceGroup(
        options = options,
        selected = selected,
        onSelected = onSelected,
        enabled = enabled,
    )
    if (error) {
        PreferencePersistError(R.string.settings_display_post_image_corners_persist_failed)
    }
}

/**
 * #989 — délimiteur des cellules du picker de smileys. Extrait comme ses voisins pour garder l'écran
 * hôte sous le budget de complexité de detekt. « Aucun » est le défaut : le délimiteur aide à
 * repérer une vignette sur un corpus très hétérogène, il ne change PAS la taille des smileys — le
 * preset qui agrandissait les petits a été rejeté parce qu'il faisait promettre au picker une taille
 * que le message ne respecte pas (#1022).
 */
@Composable
private fun SmileyPickerDecorationSetting(
    selected: SmileyPickerDecoration,
    enabled: Boolean,
    error: Boolean,
    onSelected: (SmileyPickerDecoration) -> Unit,
) {
    val options = listOf(
        RedfaceSettingsChoice(
            SmileyPickerDecoration.NONE,
            stringResource(R.string.settings_display_smiley_decoration_none),
        ),
        RedfaceSettingsChoice(
            SmileyPickerDecoration.OUTLINE,
            stringResource(R.string.settings_display_smiley_decoration_outline),
        ),
        RedfaceSettingsChoice(
            SmileyPickerDecoration.SEPARATORS,
            stringResource(R.string.settings_display_smiley_decoration_separators),
        ),
    )
    Text(
        text = stringResource(R.string.settings_display_smiley_decoration_title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = stringResource(R.string.settings_display_smiley_decoration_intro),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    RedfaceSettingsChoiceGroup(
        options = options,
        selected = selected,
        onSelected = onSelected,
        enabled = enabled,
    )
    if (error) {
        PreferencePersistError(R.string.settings_display_smiley_decoration_persist_failed)
    }
}

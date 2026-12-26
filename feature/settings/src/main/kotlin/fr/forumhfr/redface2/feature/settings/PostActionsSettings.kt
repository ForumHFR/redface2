package fr.forumhfr.redface2.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.PostActionFormat
import fr.forumhfr.redface2.core.domain.preferences.PostActionPlacement
import fr.forumhfr.redface2.core.domain.preferences.PostActionPreferences
import fr.forumhfr.redface2.core.domain.preferences.PostHeaderEmphasis
import fr.forumhfr.redface2.core.ui.post.PostActionRow
import fr.forumhfr.redface2.core.ui.post.PostActions
import fr.forumhfr.redface2.core.ui.post.PostCardShell
import fr.forumhfr.redface2.core.ui.post.PostHeaderDate
import fr.forumhfr.redface2.core.ui.post.PostIdentityBand
import fr.forumhfr.redface2.core.ui.post.PostIdentityHeader
import fr.forumhfr.redface2.core.ui.post.postHeaderColors
import fr.forumhfr.redface2.core.ui.settings.RedfaceSettingsChoice
import fr.forumhfr.redface2.core.ui.settings.RedfaceSettingsChoiceGroup
import fr.forumhfr.redface2.core.ui.theme.LocalDisplayMetrics

@Composable
internal fun PostActionsSettings(state: SettingsState, onIntent: (SettingsIntent) -> Unit) {
    Text(
        text = stringResource(R.string.settings_post_actions_placement),
        style = MaterialTheme.typography.titleMedium,
    )
    Text(
        text = stringResource(R.string.settings_post_actions_description),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    RedfaceSettingsChoiceGroup(
        options = listOf(
            RedfaceSettingsChoice(PostActionPlacement.TOP, stringResource(R.string.settings_post_actions_top)),
            RedfaceSettingsChoice(PostActionPlacement.BOTTOM, stringResource(R.string.settings_post_actions_bottom)),
            RedfaceSettingsChoice(PostActionPlacement.BOTH, stringResource(R.string.settings_post_actions_both)),
        ),
        selected = state.postActions.placement,
        enabled = !state.isUpdatingPostActions,
        onSelected = { onIntent(SettingsIntent.PostActionPlacementChanged(it)) },
    )
    Text(
        text = stringResource(R.string.settings_post_actions_format),
        style = MaterialTheme.typography.titleMedium,
    )
    RedfaceSettingsChoiceGroup(
        options = listOf(
            RedfaceSettingsChoice(PostActionFormat.TEXT, stringResource(R.string.settings_post_actions_text)),
            RedfaceSettingsChoice(PostActionFormat.ICONS, stringResource(R.string.settings_post_actions_icons)),
        ),
        selected = state.postActions.format,
        enabled = !state.isUpdatingPostActions,
        onSelected = { onIntent(SettingsIntent.PostActionFormatChanged(it)) },
    )
    DisplayToggleRow(
        title = stringResource(R.string.settings_quotes_replace_reply_title),
        description = stringResource(R.string.settings_quotes_replace_reply_description),
        checked = state.postActions.quotesReplaceReply,
        enabled = !state.isUpdatingPostActions,
        onCheckedChange = { onIntent(SettingsIntent.QuotesReplaceReplyChanged(it)) },
    )
    if (state.postActionsError) {
        PreferencePersistError(R.string.settings_post_actions_persist_failed)
    }
    PostActionsPreview(state.postActions, state.themeColorPreferences.postHeaderEmphasis)
}

/** Fixed sample, so the preview shortens its date the way a real header does. */
private val PreviewDate = PostHeaderDate("29/12 12:12:12", short = "29/12 12:12", day = "29/12")

@Composable
private fun PostActionsPreview(preferences: PostActionPreferences, emphasis: PostHeaderEmphasis) {
    val actions = PostActions(onQuote = {}, onToggleMultiQuote = {}, onEdit = {}, interactive = false)
    val metrics = LocalDisplayMetrics.current
    val horizontalPadding = Modifier.padding(horizontal = metrics.cardBodyHorizontal)
    val colors = postHeaderColors(emphasis)
    PostCardShell(
        modifier = Modifier.clearAndSetSemantics {},
        header = {
            PostIdentityBand(containerColor = colors.containerColor, contentColor = colors.contentColor) {
                PostIdentityHeader(
                    author = stringResource(R.string.settings_colors_preview_pseudo),
                    avatarUrl = null,
                    date = PreviewDate,
                    modifier = horizontalPadding.padding(vertical = metrics.cardHeaderVertical),
                    supportingContentColorOverride = colors.contentColor
                        .takeIf { emphasis == PostHeaderEmphasis.VIVID },
                    actions = actions.forHeader(preferences),
                    trailing = { PreviewPostMenu() },
                )
            }
        },
        body = {
            Text(
                text = stringResource(R.string.settings_post_actions_preview_body),
                style = MaterialTheme.typography.bodyMedium,
                modifier = horizontalPadding.padding(
                    top = metrics.cardBodyTop,
                    bottom = if (preferences.placement.showsBottom) 0.dp else metrics.cardBodyBottom,
                ),
            )
        },
        footer = if (preferences.placement.showsBottom) {
            { PostActionRow(actions, preferences.format, Modifier.fillMaxWidth().then(horizontalPadding)) }
        } else {
            null
        },
    )
}

@Composable
private fun PreviewPostMenu() {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.settings_post_actions_preview_menu),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

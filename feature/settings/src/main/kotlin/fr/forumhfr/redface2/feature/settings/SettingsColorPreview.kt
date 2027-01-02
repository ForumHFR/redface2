package fr.forumhfr.redface2.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.PostHeaderEmphasis
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.RowReadState
import fr.forumhfr.redface2.core.ui.forumRowTextStyles
import fr.forumhfr.redface2.core.ui.post.postHeaderColors
import fr.forumhfr.redface2.core.ui.post.readingContentColors
import fr.forumhfr.redface2.core.ui.post.spoilerContainerColor
import fr.forumhfr.redface2.core.ui.theme.FlagPalette

internal const val SETTINGS_COLOR_PREVIEW_TAG = "settings_color_preview"
internal const val SETTINGS_COLOR_PREVIEW_POST_TAG = "settings_color_preview_post"
internal const val SETTINGS_COLOR_PREVIEW_HEADER_TAG = "settings_color_preview_header"
internal const val SETTINGS_COLOR_PREVIEW_QUOTE_TAG = "settings_color_preview_quote"
internal const val SETTINGS_COLOR_PREVIEW_SPOILER_TAG = "settings_color_preview_spoiler"
internal val SettingsColorPreviewPostContainerColorKey = SemanticsPropertyKey<Color>(
    "SettingsColorPreviewPostContainerColor",
)
internal val SettingsColorPreviewHeaderContainerColorKey = SemanticsPropertyKey<Color>(
    "SettingsColorPreviewHeaderContainerColor",
)
internal val SettingsColorPreviewQuoteContainerColorKey = SemanticsPropertyKey<Color>(
    "SettingsColorPreviewQuoteContainerColor",
)
internal val SettingsColorPreviewQuoteAccentColorKey = SemanticsPropertyKey<Color>(
    "SettingsColorPreviewQuoteAccentColor",
)
internal val SettingsColorPreviewSpoilerContainerColorKey = SemanticsPropertyKey<Color>(
    "SettingsColorPreviewSpoilerContainerColor",
)

private val PREVIEW_QUOTE_ACCENT_WIDTH: Dp = 4.dp
private val PREVIEW_QUOTE_TEXT_GUTTER: Dp = 12.dp
private val PREVIEW_QUOTE_CONTENT_PADDING: Dp = 6.dp

/** Live colour preview for Settings > Display > Colours. */
@Composable
internal fun SettingsColorPreview(
    preferences: ThemeColorPreferences,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
    showDarkHint: Boolean = false,
) {
    RedfaceTheme(darkTheme = darkTheme, themeColorPreferences = preferences) {
        val previewDescription = stringResource(R.string.settings_colors_preview_description)
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .testTag(SETTINGS_COLOR_PREVIEW_TAG)
                .semantics {
                    contentDescription = previewDescription
                },
            color = MaterialTheme.colorScheme.background,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val title = if (showDarkHint) {
                    R.string.settings_colors_preview_dark
                } else {
                    R.string.settings_colors_preview_title
                }
                Text(
                    text = stringResource(title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                PreviewTopic(RowReadState.UNREAD, R.string.settings_colors_preview_unread, "15:32")
                PreviewTopic(RowReadState.READ, R.string.settings_colors_preview_read, "14:20")
                PreviewPost(preferences.postHeaderEmphasis)
            }
        }
    }
}

@Composable
private fun PreviewTopic(state: RowReadState, title: Int, time: String) {
    val text = forumRowTextStyles(state, MaterialTheme.typography.bodyMedium)
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            modifier = Modifier.padding(top = 5.dp).size(10.dp),
            color = FlagPalette.Cyan,
            shape = CircleShape,
            content = {},
        )
        Text(
            text = stringResource(title),
            modifier = Modifier.alignByBaseline(),
            style = text.titleStyle,
            color = text.titleColor,
        )
        Text(
            text = time,
            modifier = Modifier.alignByBaseline(),
            style = text.metadataStyle,
            color = text.metadataColor,
        )
    }
}

@Composable
private fun PreviewPost(postHeaderEmphasis: PostHeaderEmphasis) {
    val postContainerColor = MaterialTheme.colorScheme.surfaceContainer
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(SETTINGS_COLOR_PREVIEW_POST_TAG)
            .semantics {
                this[SettingsColorPreviewPostContainerColorKey] = postContainerColor
            },
        color = postContainerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column {
            PreviewHeader(postHeaderEmphasis)
            PreviewBody()
        }
    }
}

@Composable
private fun PreviewHeader(postHeaderEmphasis: PostHeaderEmphasis) {
    val headerColors = postHeaderColors(postHeaderEmphasis)
    Surface(
        modifier = Modifier
            .testTag(SETTINGS_COLOR_PREVIEW_HEADER_TAG)
            .semantics {
                this[SettingsColorPreviewHeaderContainerColorKey] = headerColors.containerColor
            },
        color = headerColors.containerColor,
        contentColor = headerColors.contentColor,
    ) {
        val pseudo = stringResource(R.string.settings_colors_preview_pseudo)
        val date = stringResource(R.string.settings_colors_preview_date)
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = pseudo,
                modifier = Modifier.alignByBaseline(),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = date,
                modifier = Modifier.alignByBaseline(),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun PreviewBody() {
    val readingColors = readingContentColors()
    Column(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.settings_colors_preview_body),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.settings_colors_preview_link),
                style = MaterialTheme.typography.bodyMedium,
                color = readingColors.linkColor,
            )
        }
        PreviewQuote()
        PreviewFooter()
    }
}

@Composable
private fun PreviewQuote() {
    val readingColors = readingContentColors()
    val quoteContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val quoteAccentColor = MaterialTheme.colorScheme.primary
    Card(
        modifier = Modifier
            .testTag(SETTINGS_COLOR_PREVIEW_QUOTE_TAG)
            .semantics {
                this[SettingsColorPreviewQuoteContainerColorKey] = quoteContainerColor
                this[SettingsColorPreviewQuoteAccentColorKey] = quoteAccentColor
            },
        colors = CardDefaults.cardColors(containerColor = quoteContainerColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        color = quoteAccentColor,
                        topLeft = Offset.Zero,
                        size = Size(
                            width = PREVIEW_QUOTE_ACCENT_WIDTH.toPx(),
                            height = this.size.height,
                        ),
                    )
                }
                .padding(
                    start = PREVIEW_QUOTE_ACCENT_WIDTH + PREVIEW_QUOTE_TEXT_GUTTER,
                    top = PREVIEW_QUOTE_CONTENT_PADDING,
                    end = PREVIEW_QUOTE_CONTENT_PADDING,
                    bottom = PREVIEW_QUOTE_CONTENT_PADDING,
                ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_colors_preview_quote_author),
                style = MaterialTheme.typography.labelMedium,
                color = readingColors.onBodyVariant,
            )
            Text(
                text = stringResource(R.string.settings_colors_preview_quote_body),
                style = MaterialTheme.typography.bodyMedium,
                color = readingColors.onBody,
            )
        }
    }
}

@Composable
private fun PreviewSpoiler() {
    val readingColors = readingContentColors()
    val spoilerContainerColor = spoilerContainerColor()
    Card(
        modifier = Modifier
            .testTag(SETTINGS_COLOR_PREVIEW_SPOILER_TAG)
            .semantics {
                this[SettingsColorPreviewSpoilerContainerColorKey] = spoilerContainerColor
            },
        colors = CardDefaults.cardColors(containerColor = spoilerContainerColor),
    ) {
        Text(
            text = stringResource(R.string.settings_colors_preview_spoiler),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = readingColors.onBodyVariant,
            modifier = Modifier.padding(PREVIEW_QUOTE_CONTENT_PADDING),
        )
    }
}

@Composable
private fun PreviewFooter() {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        PreviewSpoiler()
        val replyContainerColor = MaterialTheme.colorScheme.primaryContainer
        Button(
            onClick = {},
            colors = ButtonDefaults.buttonColors(
                containerColor = replyContainerColor,
                contentColor = contentColorFor(replyContainerColor),
            ),
        ) {
            Text(stringResource(R.string.settings_colors_preview_button))
        }
    }
}

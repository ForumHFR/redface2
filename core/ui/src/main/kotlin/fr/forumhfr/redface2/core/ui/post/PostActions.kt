package fr.forumhfr.redface2.core.ui.post

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.PostActionFormat
import fr.forumhfr.redface2.core.domain.preferences.PostActionPreferences
import fr.forumhfr.redface2.core.ui.R
import fr.forumhfr.redface2.core.ui.icon.RedfaceVectorIcon

/** Visible capabilities, shared by both placements of a card. Null callbacks omit their buttons. */
data class PostActions(
    val onQuote: (() -> Unit)? = null,
    val onToggleMultiQuote: (() -> Unit)? = null,
    val onEdit: (() -> Unit)? = null,
    val multiQuoteSelected: Boolean = false,
    val quoteLongPress: PostQuoteLongPress? = null,
    val interactive: Boolean = true,
) {
    internal val count: Int get() = listOfNotNull(onQuote, onToggleMultiQuote, onEdit).size
    val isEmpty: Boolean get() = onQuote == null && onToggleMultiQuote == null && onEdit == null

    fun forHeader(preferences: PostActionPreferences): PostHeaderActions? =
        takeIf { preferences.placement.showsTop && !isEmpty }?.let { PostHeaderActions(it, preferences.format) }
}

data class PostQuoteLongPress(val label: String, val onClick: () -> Unit)

data class PostHeaderActions(val actions: PostActions, val format: PostActionFormat)

internal val PostActionTargetSize = 48.dp

@Composable
fun PostActionRow(
    actions: PostActions,
    format: PostActionFormat,
    modifier: Modifier = Modifier,
    inHeader: Boolean = false,
) {
    val readingColors = readingContentColors()
    val actionColor = if (inHeader) LocalContentColor.current else readingColors.linkColor
    val toggleColor = if (inHeader || actions.multiQuoteSelected) actionColor else readingColors.onBodyVariant
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.End) {
        actions.onEdit?.let { edit ->
            PostActionButton(
                label = PostActionLabel(stringResource(R.string.post_action_edit), R.drawable.ic_ms_rate_review),
                appearance = PostActionAppearance(format, actionColor, inHeader, actions.interactive),
                onClick = edit,
            )
        }
        actions.onToggleMultiQuote?.let { toggle ->
            PostActionButton(
                label = multiQuoteLabel(actions.multiQuoteSelected),
                appearance = PostActionAppearance(format, toggleColor, inHeader, actions.interactive),
                onClick = toggle,
            )
        }
        actions.onQuote?.let { quote ->
            PostActionButton(
                label = PostActionLabel(stringResource(R.string.post_header_quote), R.drawable.ic_ms_chat),
                appearance = PostActionAppearance(format, actionColor, inHeader, actions.interactive),
                onClick = quote,
                longPress = actions.quoteLongPress,
            )
        }
    }
}

private data class PostActionLabel(
    val text: String,
    @DrawableRes val icon: Int,
    val description: String = text,
    val selected: Boolean? = null,
)

private data class PostActionAppearance(
    val format: PostActionFormat,
    val color: Color,
    val inHeader: Boolean,
    val interactive: Boolean,
)

@Composable
private fun multiQuoteLabel(selected: Boolean): PostActionLabel = if (selected) {
    PostActionLabel(
        text = stringResource(R.string.post_action_multi_quote_selected),
        icon = R.drawable.ic_ms_mark_chat_read,
        description = stringResource(R.string.post_header_multi_quote_remove),
        selected = true,
    )
} else {
    PostActionLabel(
        text = stringResource(R.string.post_action_multi_quote_add),
        icon = R.drawable.ic_ms_chat_add_on,
        description = stringResource(R.string.post_header_multi_quote_add),
        selected = false,
    )
}

@Composable
private fun PostActionButton(
    label: PostActionLabel,
    appearance: PostActionAppearance,
    onClick: () -> Unit,
    longPress: PostQuoteLongPress? = null,
) {
    val iconOnly = appearance.format == PostActionFormat.ICONS
    val semantics = if (appearance.interactive) {
        Modifier.semantics {
            if (iconOnly || label.selected != null) contentDescription = label.description
            label.selected?.let { selected = it }
        }
    } else {
        Modifier.clearAndSetSemantics {}
    }
    val interaction = when {
        // Claim taps before the list's double-tap refresh detector. Drags still reach the list.
        !appearance.interactive -> Modifier.pointerInput(Unit) { detectTapGestures {} }
        longPress == null -> Modifier.clickable(role = Role.Button, onClick = onClick)
        else -> Modifier.combinedClickable(
            role = Role.Button,
            onClick = onClick,
            onLongClick = longPress.onClick,
            onLongClickLabel = longPress.label,
        )
    }
    if (iconOnly) {
        Box(
            modifier = Modifier.size(PostActionTargetSize).clip(CircleShape).then(interaction).then(semantics),
            contentAlignment = Alignment.Center,
        ) {
            RedfaceVectorIcon(label.icon, tint = appearance.color)
        }
    } else {
        PostActionTextButton(label, appearance, interaction.then(semantics))
    }
}

@Composable
private fun PostActionTextButton(
    label: PostActionLabel,
    appearance: PostActionAppearance,
    interaction: Modifier,
) {
    val labelStyle = MaterialTheme.typography.labelLarge
    val lineHeight = labelStyle.lineHeight
    // Reserve the extra line height at larger font scales even when Text trims the outer leading.
    val minimumHeight = if (lineHeight.isSp) {
        val scaledLineHeight = with(LocalDensity.current) { lineHeight.toDp() }
        PostActionTargetSize + (scaledLineHeight - lineHeight.value.dp).coerceAtLeast(0.dp)
    } else {
        PostActionTargetSize
    }
    val target = if (appearance.inHeader || minimumHeight > PostActionTargetSize) {
        Modifier.heightIn(min = minimumHeight)
    } else {
        Modifier
    }
    val labelSemantics = if (appearance.interactive && label.selected != null) {
        Modifier.clearAndSetSemantics {}
    } else {
        Modifier
    }
    // Keep the Material text button's measurement and centering across every gesture mode.
    CompositionLocalProvider(LocalContentColor provides appearance.color) {
        Box(
            modifier = target
                .minimumInteractiveComponentSize()
                .clip(ButtonDefaults.textShape)
                .then(interaction),
            propagateMinConstraints = true,
        ) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minWidth = ButtonDefaults.MinWidth, minHeight = ButtonDefaults.MinHeight)
                    .padding(ButtonDefaults.TextButtonContentPadding),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(labelSemantics) {
                    Text(label.text, style = labelStyle)
                }
            }
        }
    }
}

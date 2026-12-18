package fr.forumhfr.redface2.core.ui.post

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.ui.R

/** Reuses the quote capabilities supplied by the reading surface, including the topic long press. */
@Composable
fun PostHeaderQuoteActions(
    onQuote: (() -> Unit)?,
    onToggleMultiQuote: (() -> Unit)?,
    multiQuoteSelected: Boolean = false,
    onQuoteLongPress: (() -> Unit)? = null,
    quoteLongPressLabel: String? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (onToggleMultiQuote != null) {
            val label = stringResource(
                if (multiQuoteSelected) {
                    R.string.post_header_multi_quote_remove
                } else {
                    R.string.post_header_multi_quote_add
                },
            )
            QuoteActionIcon(
                icon = if (multiQuoteSelected) R.drawable.ic_quote_selected else R.drawable.ic_quote_add,
                label = label,
                interaction = Modifier
                    .clickable(role = Role.Button, onClick = onToggleMultiQuote)
                    .semantics { selected = multiQuoteSelected },
            )
        }
        if (onQuote != null) {
            val interaction = if (onQuoteLongPress != null) {
                Modifier.combinedClickable(
                    role = Role.Button,
                    onClick = onQuote,
                    onLongClick = onQuoteLongPress,
                    onLongClickLabel = quoteLongPressLabel,
                )
            } else {
                Modifier.clickable(role = Role.Button, onClick = onQuote)
            }
            QuoteActionIcon(
                icon = R.drawable.ic_editor_quote,
                label = stringResource(R.string.post_header_quote),
                interaction = interaction,
            )
        }
    }
}

@Composable
private fun QuoteActionIcon(icon: Int, label: String, interaction: Modifier) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .then(interaction)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painter = painterResource(icon), contentDescription = null)
    }
}

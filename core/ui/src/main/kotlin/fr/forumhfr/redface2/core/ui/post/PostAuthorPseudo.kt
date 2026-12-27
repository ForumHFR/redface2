package fr.forumhfr.redface2.core.ui.post

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.model.AuthorRole
import fr.forumhfr.redface2.core.ui.theme.rememberPseudoSheen

/**
 * Pseudo and staff pill of a post, for the [PostIdentityHeader] `pseudo` slot of topics and private
 * messages. The pseudo text node carries the profile tap and the slot's single `heading()` (#884).
 *
 * [sheenOverride] replaces the metal of a creator or regular with a plain colour, for moderation posts.
 */
@Composable
fun PostAuthorPseudo(
    author: String,
    role: AuthorRole?,
    onClick: (() -> Unit)?,
    onClickLabel: String?,
    sheenOverride: Color? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tap = if (onClick != null) {
            Modifier.clickable(onClick = onClick, role = Role.Button, onClickLabel = onClickLabel)
        } else {
            Modifier
        }
        val pseudoModifier = Modifier
            .weight(weight = 1f, fill = false)
            .then(tap)
            .semantics { heading() }
        val sheen = rememberPseudoSheen(author)
        if (sheen != null) {
            CreatorPseudoText(
                author = author,
                modifier = pseudoModifier,
                sheen = sheen,
                colorOverride = sheenOverride,
            )
        } else {
            Text(
                text = author,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = pseudoModifier,
            )
        }
        role?.let { AuthorRolePill(role = it) }
    }
}

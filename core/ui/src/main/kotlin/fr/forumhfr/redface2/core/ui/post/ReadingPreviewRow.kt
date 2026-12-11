package fr.forumhfr.redface2.core.ui.post

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.ui.R
import fr.forumhfr.redface2.core.ui.loading.SkeletonBox

/** Plain, already filtered content only. No URLs, selection, links, actions or media loaders. */
data class ReadingPreviewRow(
    val author: String,
    val excerpt: String?,
    val imageCount: Int = 0,
)

/** Static stand-in for a measured reading item. Null text denotes a masked author. */
@Composable
fun ReadingPostPreview(row: ReadingPreviewRow, fullWidth: Boolean, modifier: Modifier = Modifier) {
    val shape = if (fullWidth) Modifier else Modifier.clip(MaterialTheme.shapes.large)
    Column(
        modifier.fillMaxWidth().clipToBounds().then(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (row.excerpt == null) {
            Text(
                stringResource(R.string.post_hidden_by_author, row.author),
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonBox(Modifier.size(32.dp).clip(CircleShape), animated = false)
                Text(row.author, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
            if (row.excerpt.isNotEmpty()) {
                Text(row.excerpt, style = MaterialTheme.typography.bodyLarge, overflow = TextOverflow.Ellipsis)
            }
            repeat(row.imageCount) {
                SkeletonBox(Modifier.fillMaxWidth().height(160.dp), animated = false)
            }
        }
    }
}

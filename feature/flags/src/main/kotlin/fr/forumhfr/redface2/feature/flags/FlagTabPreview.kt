package fr.forumhfr.redface2.feature.flags

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.CategoryBandStyle
import fr.forumhfr.redface2.core.ui.FlagItemDivider
import fr.forumhfr.redface2.core.ui.FlagMarker
import fr.forumhfr.redface2.core.ui.FlagMetadata
import fr.forumhfr.redface2.core.ui.ForumListRowContent
import fr.forumhfr.redface2.core.ui.PagesToReadPill
import fr.forumhfr.redface2.core.ui.icon.categoryIcon
import fr.forumhfr.redface2.core.ui.loading.SkeletonBox
import fr.forumhfr.redface2.core.ui.withSubcategory

/** A missing projection always has an identity, even for a distant picker destination. */
internal data class FlagTabPreview(
    val tab: FlagTab,
    val flags: FlagsContent? = null,
    val dt: DtListUiState? = null,
    // Empty groups on real tabs imply filtering (the category catalogue has a fallback).
    // Super can also be empty simply because no topic was pinned.
    val hideReadActive: Boolean = tab != FlagTab.Super,
) {
    val skeleton: Boolean get() = flags == null && dt == null
}

/** Only already filtered local data may cross into the inert layer. Errors belong to the real body. */
internal fun resolveFlagPreview(
    tab: FlagTab,
    state: FlagsListUiState? = null,
    dt: DtListUiState = DtListUiState.Loading,
): FlagTabPreview = when (tab) {
    FlagTab.Dt -> FlagTabPreview(tab, dt = dt.takeUnless { it is DtListUiState.Error || it == DtListUiState.Loading })
    else -> FlagTabPreview(tab, flags = (state as? FlagsListUiState.Success)?.content)
}

@Composable
internal fun FlagPreviewPane(preview: FlagTabPreview, band: CategoryBandStyle) {
    if (preview.skeleton) {
        FlagTabSkeleton(preview.tab)
        return
    }
    // Bound composition to the viewport, with no active list state, nested pull or row controls.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = LocalFlagsContentTopPadding.current),
        userScrollEnabled = false,
    ) {
        when (val flags = preview.flags) {
            is FlagsContent.Flat -> if (flags.rows.isEmpty()) {
                emptyPreview(emptyStateTitle(preview.tab))
            } else {
                items(flags.rows) { PreviewFlagRow(it) }
            }
            is FlagsContent.Grouped -> groupedPreview(flags, preview, band)
            null -> when (val dt = preview.dt) {
                is DtListUiState.Content -> items(dt.items) { PreviewDtRow(it) }
                DtListUiState.NoUnread -> emptyPreview(R.string.flags_dt_no_unread)
                else -> emptyPreview(R.string.flags_dt_empty_title)
            }
        }
    }
}

private fun LazyListScope.emptyPreview(label: Int) {
    item {
        Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
        }
    }
}

private fun LazyListScope.groupedPreview(
    flags: FlagsContent.Grouped,
    preview: FlagTabPreview,
    band: CategoryBandStyle,
) {
    val tab = preview.tab
    if (flags.sections.isEmpty()) {
        emptyPreview(if (preview.hideReadActive) R.string.flags_no_unread_category else emptyStateTitle(tab))
    }
    flags.sections.forEach { section ->
        item {
            CategoryHeaderBand(
                section.catId,
                section.catName ?: stringResource(R.string.flags_category_fallback, section.catId),
                band,
                onClick = null,
            )
        }
        if (section.topics.isEmpty()) {
            item {
                Text(
                    stringResource(emptySectionLabel(tab)),
                    Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(section.topics) { PreviewFlagRow(it) }
        }
    }
}

@Composable
private fun PreviewFlagRow(row: FlagRowUiModel) {
    ForumListRowContent(
        title = row.title,
        metadata = flagRowMetadata(row).withSubcategory(row.subcatName),
        emphasized = row.hasUnread,
        leading = {
            FlagMarker(row.markerStyle, row.flag.type, row.flag.isFavorite, row.hasUnread, categoryIcon(row.cat))
        },
        trailing = if (row.hasUnread && row.pagesToRead > 0) {
            { PagesToReadPill(row.pagesToRead) }
        } else {
            null
        },
    )
    FlagItemDivider()
}

@Composable
private fun PreviewDtRow(item: DtListItem) {
    val conversation = (item as? DtListItem.InboxBacked)?.conversation
    val unread = conversation?.hasUnread == true
    ForumListRowContent(
        title = conversation?.subject ?: stringResource(R.string.flags_dt_storage_only_title, item.threadId),
        metadata = FlagMetadata(
            start = stringResource(R.string.flags_dt_multi_recipient),
            end = item.resumePage?.let { stringResource(R.string.flags_dt_resume_badge, it) }.orEmpty(),
        ),
        emphasized = unread,
        leading = { DtUnreadDot(unread) },
    )
    FlagItemDivider()
}

@Composable
internal fun FlagTabSkeleton(tab: FlagTab) {
    Column(
        Modifier.fillMaxSize().padding(top = LocalFlagsContentTopPadding.current).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(flagTabLabel(tab)), style = MaterialTheme.typography.labelLarge)
        repeat(8) {
            SkeletonBox(Modifier.fillMaxWidth(0.8f).height(18.dp), animated = false)
            SkeletonBox(Modifier.fillMaxWidth(0.45f).height(12.dp), animated = false)
        }
    }
}

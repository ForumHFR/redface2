package fr.forumhfr.redface2.feature.flags

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.auth.SessionExpiredException
import fr.forumhfr.redface2.core.domain.error.HfrRestBlock
import fr.forumhfr.redface2.core.domain.error.HfrRestBlockedException
import fr.forumhfr.redface2.core.domain.error.classifyHfrError
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshIssue
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshStatus
import fr.forumhfr.redface2.core.model.FlagFailureKind
import fr.forumhfr.redface2.core.ui.error.sharedLabelResOrNull
import fr.forumhfr.redface2.core.ui.icon.RedfaceVectorIcon
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.serialization.SerializationException
import fr.forumhfr.redface2.core.ui.R as CoreUiR

internal const val FLAGS_STATUS_BANNER_TEST_TAG = "flags-status-banner"

internal val FlagsListUiState.Success.hasRefreshBanner: Boolean
    get() = !showsGlobalLimits &&
        (refreshStatus == FlagRefreshStatus.PARTIAL || refreshStatus == FlagRefreshStatus.FAILED)

internal val FlagsListUiState?.isRestBlocked: Boolean get() = when (this) {
    is FlagsListUiState.Success -> coverage.categories.any { it.failure == FlagFailureKind.BLOCKED }
    is FlagsListUiState.Failure -> cause is HfrRestBlockedException
    else -> false
}

internal fun FlagsListUiState?.showsRefreshBanner(block: HfrRestBlock?): Boolean =
    block != null || isRestBlocked || this is FlagsListUiState.Failure ||
        (this as? FlagsListUiState.Success)?.hasRefreshBanner == true

internal fun FlagsListUiState?.suppressesRefreshWarning(block: HfrRestBlock?): Boolean =
    showsGlobalLimits || showsRefreshBanner(block)

@Composable
internal fun FlagsRestBlockedBanner(
    block: HfrRestBlock?,
    onRetry: () -> Unit,
    snapshot: FlagsListUiState.Success? = null,
    userProxyEnabled: Boolean = false,
) {
    val message = when (block?.statusCode) {
        429 -> rateLimitedMessage(block.until)
        403 -> BannerMessage(
            stringResource(R.string.flags_banner_version_refused),
            stringResource(R.string.flags_hfr_version_refused),
        )
        else -> BannerMessage(
            stringResource(R.string.flags_banner_blocked),
            stringResource(R.string.flags_hfr_blocked),
        )
    }
    FlagsStatusBanner(
        message = message,
        action = if (block == null) retryAction(onRetry) else null,
        details = bannerDetails(snapshot?.cachedAt, snapshot?.refreshIssue, userProxyEnabled),
    )
}

@Composable
private fun rateLimitedMessage(until: Instant): BannerMessage {
    val seconds by produceState(secondsUntil(until), until) {
        while (true) {
            value = secondsUntil(until)
            delay(1_000)
        }
    }
    val remaining = if (seconds <= 99) {
        stringResource(R.string.flags_banner_seconds, seconds)
    } else {
        stringResource(R.string.flags_banner_minutes, seconds / 60, seconds % 60)
    }
    return BannerMessage(
        stringResource(R.string.flags_banner_rate_limited, remaining),
        stringResource(R.string.flags_hfr_rate_limited, until.formatInLocalTime("HH:mm:ss")),
    )
}

private fun secondsUntil(until: Instant): Long {
    val remaining = Duration.between(Instant.now(), until)
    return remaining.plusMillis(999).seconds.coerceAtLeast(1)
}

/** Snapshot state, so filters and Room reloads cannot dismiss this banner. */
@Composable
internal fun FlagsRefreshBanner(
    state: FlagsListUiState.Success,
    onRetry: () -> Unit,
    onLogin: () -> Unit,
    userProxyEnabled: Boolean = false,
) {
    if (!state.hasRefreshBanner) return
    val failures = state.coverage.categories.mapNotNull { it.failure }
    val sessionExpired = FlagFailureKind.SESSION in failures
    val schemaFailure = FlagFailureKind.SCHEMA in failures
    val failed = state.refreshStatus == FlagRefreshStatus.FAILED && !sessionExpired && !schemaFailure
    val message = when {
        sessionExpired -> sessionBannerMessage()
        schemaFailure -> schemaBannerMessage()
        failed -> failedBannerMessage(state.cachedAt)
        else -> partialBannerMessage(state)
    }
    FlagsStatusBanner(
        message = message,
        action = if (sessionExpired) {
            loginAction(onLogin)
        } else {
            retryAction(onRetry)
        },
        details = bannerDetails(state.cachedAt.takeUnless { failed }, state.refreshIssue, userProxyEnabled),
    )
}

@Composable
internal fun FlagsRefreshBanner(
    state: FlagsListUiState.Failure,
    onRetry: () -> Unit,
    onLogin: () -> Unit,
    userProxyEnabled: Boolean = false,
) {
    val message = when (val cause = state.cause) {
        is SessionExpiredException -> sessionBannerMessage()
        is SerializationException -> schemaBannerMessage()
        else -> BannerMessage(
            stringResource(R.string.flags_banner_failed),
            stringResource(classifyHfrError(cause).sharedLabelResOrNull() ?: R.string.flags_error),
        )
    }
    FlagsStatusBanner(
        message = message,
        action = if (state.cause is SessionExpiredException) loginAction(onLogin) else retryAction(onRetry),
        details = bannerDetails(null, null, userProxyEnabled),
    )
}

@Composable
private fun sessionBannerMessage() = BannerMessage(
    stringResource(R.string.flags_banner_session_expired),
    stringResource(R.string.flags_session_expired),
)

@Composable
private fun schemaBannerMessage() = BannerMessage(
    stringResource(R.string.flags_banner_invalid_response),
    stringResource(R.string.flags_invalid_response),
)

@Composable
private fun failedBannerMessage(cachedAt: Instant?): BannerMessage = if (cachedAt == null) {
    BannerMessage(
        stringResource(R.string.flags_banner_failed),
        stringResource(R.string.flags_update_failed),
    )
} else {
    BannerMessage(
        stringResource(R.string.flags_banner_cached_failure, cachedAt.formatInLocalTime("dd/MM HH:mm")),
        stringResource(R.string.flags_cached_update_failed, cachedAt.formatInLocalTime("dd/MM à HH:mm")),
    )
}

@Composable
private fun partialBannerMessage(state: FlagsListUiState.Success): BannerMessage {
    val count = state.coverage.categories.filter { it.failure != null || it.lastSuccessAt == null }
        .map { it.cat }.filter { it > 0 }.distinct().size
    return BannerMessage(
        pluralStringResource(R.plurals.flags_partially_updated_short, count, count),
        pluralStringResource(R.plurals.flags_partially_updated, count, count),
    )
}

@Composable
private fun bannerDetails(cachedAt: Instant?, issue: FlagRefreshIssue?, userProxyEnabled: Boolean): List<String> {
    val cache = cachedAt?.let {
        stringResource(R.string.flags_banner_cache_date, it.formatInLocalTime("dd/MM à HH:mm"))
    }
    val stickies = issue?.takeIf { it.stickyCategories.isNotEmpty() }?.let { stickyBannerDetail(it) }
    val proxy = if (userProxyEnabled) stringResource(R.string.flags_banner_proxy) else null
    return listOfNotNull(cache, stickies, proxy)
}

@Composable
private fun stickyBannerDetail(issue: FlagRefreshIssue): String {
    val count = issue.stickyCategories.size
    // Room retains category IDs only until the catalogue supplies all names.
    return if (issue.stickyCategories.any { it.name.isNullOrBlank() }) {
        pluralStringResource(R.plurals.flags_missing_stickies_unnamed, count, count)
    } else {
        pluralStringResource(R.plurals.flags_missing_stickies, count, issue.stickyCategoryLabels { "" })
    }
}

private data class BannerMessage(val summary: String, val description: String)

private data class BannerAction(@StringRes val label: Int, @DrawableRes val icon: Int, val onClick: () -> Unit)

private fun retryAction(onRetry: () -> Unit) =
    BannerAction(R.string.flags_retry, CoreUiR.drawable.ic_ms_cached, onRetry)

private fun loginAction(onLogin: () -> Unit) =
    BannerAction(R.string.flags_banner_login, R.drawable.ic_flags_login, onLogin)

@Composable
private fun FlagsStatusBanner(message: BannerMessage, action: BannerAction?, details: List<String>) {
    var showDetails by remember { mutableStateOf(false) }
    val detailsLabel = stringResource(R.string.flags_banner_details)
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().testTag(FLAGS_STATUS_BANNER_TEST_TAG),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.weight(1f)
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClickLabel = detailsLabel) { showDetails = true }
                    .semantics {
                        contentDescription = message.description
                        // Only the stable incident description is announced. The countdown is visual.
                        liveRegion = LiveRegionMode.Polite
                    }
                    .padding(start = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.clearAndSetSemantics {}) {
                    Text(
                        text = message.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (action != null) BannerActionButton(action)
        }
    }
    if (showDetails) {
        FlagsBannerDetailsDialog(message.description, details, action) { showDetails = false }
    }
}

@Composable
private fun BannerActionButton(action: BannerAction) {
    val label = stringResource(action.label)
    if (LocalDensity.current.fontScale >= 1.3f) {
        IconButton(onClick = action.onClick) {
            RedfaceVectorIcon(resId = action.icon, contentDescription = label)
        }
    } else {
        TextButton(onClick = action.onClick) { Text(label, softWrap = false) }
    }
}

@Composable
private fun FlagsBannerDetailsDialog(
    description: String,
    details: List<String>,
    action: BannerAction?,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.flags_banner_details_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(description)
                details.forEach { Text(it) }
            }
        },
        confirmButton = {
            if (action != null) {
                TextButton(onClick = {
                    onDismiss()
                    action.onClick()
                }) { Text(stringResource(action.label)) }
            } else {
                BannerCloseButton(onDismiss)
            }
        },
        dismissButton = if (action != null) ({ BannerCloseButton(onDismiss) }) else null,
    )
}

@Composable
private fun BannerCloseButton(onDismiss: () -> Unit) {
    TextButton(onClick = onDismiss) { Text(stringResource(R.string.flags_dialog_close)) }
}

internal fun Instant.formatInLocalTime(pattern: String): String =
    DateTimeFormatter.ofPattern(pattern).withZone(ZoneId.systemDefault()).format(this)

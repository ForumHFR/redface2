package fr.forumhfr.redface2.feature.flags

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.error.HfrRestBlock
import fr.forumhfr.redface2.core.domain.error.HfrRestBlockedException
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshStatus
import fr.forumhfr.redface2.core.model.FlagFailureKind
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

internal const val FLAGS_STATUS_BANNER_TEST_TAG = "flags-status-banner"

internal val FlagsListUiState.Success.hasRefreshBanner: Boolean
    get() = refreshStatus == FlagRefreshStatus.PARTIAL || refreshStatus == FlagRefreshStatus.FAILED

internal val FlagsListUiState?.isRestBlocked: Boolean get() = when (this) {
    is FlagsListUiState.Success -> coverage.categories.any { it.failure == FlagFailureKind.BLOCKED }
    is FlagsListUiState.Failure -> cause is HfrRestBlockedException
    else -> false
}

internal fun FlagsListUiState?.showsRefreshBanner(block: HfrRestBlock?): Boolean =
    block != null || isRestBlocked || (this as? FlagsListUiState.Success)?.hasRefreshBanner == true

@Composable
internal fun FlagsRestBlockedBanner(block: HfrRestBlock?, onRetry: () -> Unit) {
    val message = when {
        block?.statusCode == 429 -> rateLimitedMessage(block.until)
        block?.statusCode == 403 -> stringResource(R.string.flags_hfr_version_refused)
        else -> stringResource(R.string.flags_hfr_blocked)
    }
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().testTag(FLAGS_STATUS_BANNER_TEST_TAG),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(message, style = MaterialTheme.typography.bodyMedium)
            if (block == null) TextButton(onClick = onRetry) { Text(stringResource(R.string.flags_retry)) }
        }
    }
}

@Composable
private fun rateLimitedMessage(until: Instant): String {
    val seconds by produceState(secondsUntil(until), until) {
        while (true) {
            value = secondsUntil(until)
            delay(1_000)
        }
    }
    return stringResource(R.string.flags_hfr_rate_limited, seconds)
}

private fun secondsUntil(until: Instant): Long {
    val remaining = Duration.between(Instant.now(), until)
    return remaining.plusMillis(999).seconds.coerceAtLeast(1)
}

/** Snapshot state, not a consumable effect: filters and Room reloads cannot dismiss this banner. */
@Composable
internal fun FlagsRefreshBanner(
    state: FlagsListUiState.Success,
    onRetry: () -> Unit,
    onLogin: () -> Unit,
) {
    if (!state.hasRefreshBanner) return
    val failures = state.coverage.categories.filter { it.failure != null }
    val sessionExpired = failures.any { it.failure == FlagFailureKind.SESSION }
    val message = refreshBannerMessage(state, sessionExpired)
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().testTag(FLAGS_STATUS_BANNER_TEST_TAG),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(message, style = MaterialTheme.typography.bodyMedium)
            state.refreshIssue?.takeIf {
                state.refreshStatus == FlagRefreshStatus.PARTIAL && !sessionExpired && it.stickyCategories.isNotEmpty()
            }?.let { issue ->
                val count = issue.stickyCategories.size
                // Room retains category IDs only; omit names until every label is available.
                val stickyMessage = if (issue.stickyCategories.any { it.name.isNullOrBlank() }) {
                    pluralStringResource(R.plurals.flags_missing_stickies_unnamed, count, count)
                } else {
                    pluralStringResource(R.plurals.flags_missing_stickies, count, issue.stickyCategoryLabels { "" })
                }
                Text(
                    stickyMessage,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            TextButton(onClick = if (sessionExpired) onLogin else onRetry) {
                Text(stringResource(if (sessionExpired) R.string.flags_login_cta else R.string.flags_retry))
            }
        }
    }
}

@Composable
private fun refreshBannerMessage(state: FlagsListUiState.Success, sessionExpired: Boolean): String {
    val failures = state.coverage.categories.filter { it.failure != null }
    return when {
        sessionExpired -> stringResource(R.string.flags_session_expired)
        failures.any { it.failure == FlagFailureKind.SCHEMA } -> stringResource(R.string.flags_invalid_response)
        state.refreshStatus == FlagRefreshStatus.FAILED -> {
            val time = state.cachedAt?.let {
                DateTimeFormatter.ofPattern("dd/MM à HH:mm").withZone(ZoneId.systemDefault()).format(it)
            }
            if (time == null) stringResource(R.string.flags_update_failed)
            else stringResource(R.string.flags_cached_update_failed, time)
        }
        failures.isEmpty() && state.coverage.isGlobalObservation -> stringResource(R.string.flags_global_limited)
        else -> {
            val count = state.coverage.categories.filter { it.failure != null || it.lastSuccessAt == null }
                .map { it.cat }.filter { it > 0 }.distinct().size
            pluralStringResource(R.plurals.flags_partially_updated, count, count)
        }
    }
}

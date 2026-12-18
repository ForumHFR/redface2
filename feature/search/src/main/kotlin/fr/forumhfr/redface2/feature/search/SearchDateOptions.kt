package fr.forumhfr.redface2.feature.search

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.forumhfr.redface2.core.model.search.SearchDateFilter
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

@Composable
internal fun SearchDateOptions(
    dateFilter: SearchDateFilter,
    onDateFilterSelected: (SearchDateFilter) -> Unit,
    clock: Clock = Clock.systemUTC(),
) {
    var pendingMode by remember { mutableStateOf<DateSelectionMode?>(null) }
    val fromFilter = dateFilter as? SearchDateFilter.From
    val onFilter = dateFilter as? SearchDateFilter.On
    SearchOptionChips(label = stringResource(R.string.search_date_label)) {
        SearchDateChip(
            label = stringResource(R.string.search_date_all),
            selected = dateFilter == SearchDateFilter.All,
            onClick = { onDateFilterSelected(SearchDateFilter.All) },
        )
        SearchDateChip(
            label = fromFilter?.label() ?: stringResource(R.string.search_date_from),
            selected = fromFilter != null,
            onClick = { pendingMode = DateSelectionMode.From },
        )
        SearchDateChip(
            label = onFilter?.label() ?: stringResource(R.string.search_date_on),
            selected = onFilter != null,
            onClick = { pendingMode = DateSelectionMode.On },
        )
    }
    pendingMode?.let { mode ->
        val today by remember(clock) {
            flow {
                while (true) {
                    val now = clock.instant().atZone(hfrTimeZone)
                    val day = now.toLocalDate()
                    emit(day)
                    val midnight = day.plusDays(1).atStartOfDay(hfrTimeZone)
                    delay(Duration.between(now, midnight).toMillis().coerceAtLeast(1))
                }
            }
        }.collectAsStateWithLifecycle(initialValue = LocalDate.now(clock.withZone(hfrTimeZone)))
        SearchDatePicker(
            initialDate = (fromFilter?.date ?: onFilter?.date ?: today).coerceAtMost(today),
            today = today,
            onDismiss = { pendingMode = null },
            onConfirm = { date ->
                pendingMode = null
                onDateFilterSelected(
                    when (mode) {
                        DateSelectionMode.From -> SearchDateFilter.From(date)
                        DateSelectionMode.On -> SearchDateFilter.On(date)
                    },
                )
            },
        )
    }
}

@Composable
private fun SearchDateChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.search_date_option_description, label)
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        modifier = Modifier.semantics { contentDescription = description },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchDatePicker(
    initialDate: LocalDate,
    today: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    // Material 3 represents calendar days as midnight UTC, independent of the device zone.
    val selectableDates = remember(today) {
        val todayMillis = today.utcMidnightMillis()
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayMillis

            override fun isSelectableYear(year: Int): Boolean = year <= today.year
        }
    }
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialDate.utcMidnightMillis(),
        selectableDates = selectableDates,
    )
    val selectedMillis = pickerState.selectedDateMillis
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    selectedMillis?.let {
                        onConfirm(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate())
                    }
                },
                enabled = selectedMillis != null && selectableDates.isSelectableDate(selectedMillis),
            ) {
                Text(stringResource(R.string.search_date_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.search_date_cancel))
            }
        },
    ) {
        DatePicker(state = pickerState)
    }
}

@Composable
internal fun SearchDateFilter.label(): String = when (this) {
    SearchDateFilter.All -> stringResource(R.string.search_date_all)
    is SearchDateFilter.From -> stringResource(R.string.search_date_from_value, date.format(searchDateFormat))
    is SearchDateFilter.On -> stringResource(R.string.search_date_on_value, date.format(searchDateFormat))
}

private fun LocalDate.utcMidnightMillis(): Long = atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

private val hfrTimeZone = ZoneId.of("Europe/Paris")
private val searchDateFormat = DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.FRANCE)

private enum class DateSelectionMode { From, On }

package dev.parsely.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.parsely.app.model.Period
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Picks the period a screen shows. The arrows step to the period before or after, of the same kind
 * and length; the menu switches between a month, a year, a financial year, a range of days and all time.
 */
@Composable
internal fun PeriodBar(period: Period, onChange: (Period) -> Unit, today: LocalDate = LocalDate.now()) {
    var menu by remember { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    // When switching kind, start from the period's last day, but not after today.
    val anchor = period.last?.let { minOf(it, today) } ?: today
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            TextButton(
                onClick = { menu = true },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            ) {
                Text(periodLabel(period, today), style = MaterialTheme.typography.titleMedium)
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Change period", modifier = Modifier.padding(start = 4.dp).size(20.dp))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Month") }, onClick = { menu = false; onChange(Period.Month(YearMonth.from(anchor))) })
                DropdownMenuItem(text = { Text("Year") }, onClick = { menu = false; onChange(Period.InYear(anchor.year)) })
                DropdownMenuItem(
                    text = { Text("Financial year") },
                    onClick = { menu = false; onChange(Period.FinancialYear.of(anchor)) },
                )
                DropdownMenuItem(text = { Text("Custom range…") }, onClick = { menu = false; picking = true })
                DropdownMenuItem(text = { Text("All time") }, onClick = { menu = false; onChange(Period.AllTime) })
            }
        }
        val previous = period.previous()
        IconButton(onClick = { previous?.let(onChange) }, enabled = previous != null) {
            Icon(Icons.Default.ChevronLeft, contentDescription = "Previous period")
        }
        val next = period.next()?.takeIf { it.startedBy(today) }
        IconButton(onClick = { next?.let(onChange) }, enabled = next != null) {
            Icon(Icons.Default.ChevronRight, contentDescription = "Next period")
        }
    }
    if (picking) {
        RangeDialog(
            initial = period as? Period.Range,
            today = today,
            onDismiss = { picking = false },
            onPick = { picking = false; onChange(it) },
        )
    }
}

/** The date picker works in UTC midnights. */
private fun LocalDate.pickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun pickerDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeDialog(initial: Period.Range?, today: LocalDate, onDismiss: () -> Unit, onPick: (Period.Range) -> Unit) {
    val todayMillis = today.pickerMillis()
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initial?.first?.pickerMillis(),
        initialSelectedEndDateMillis = initial?.last?.pickerMillis(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMillis
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    val start = state.selectedStartDateMillis
    // One day picked counts as a range of that day.
    val end = state.selectedEndDateMillis ?: start
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { if (start != null && end != null) onPick(Period.Range(pickerDate(start), pickerDate(end))) },
                enabled = start != null,
            ) { Text("Show") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DateRangePicker(state = state, modifier = Modifier.weight(1f), title = {
            Text("Pick the first and last day", Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp))
        })
    }
}

private val dayMonth = DateTimeFormatter.ofPattern("d MMM")
private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy")

/** "December 2026", "2026", "FY 2026–27", "5 Jan – 10 Feb 2026" or "All time". */
fun periodLabel(period: Period, today: LocalDate = LocalDate.now()): String = when (period) {
    is Period.Month -> monthLabel(period.month)
    is Period.InYear -> period.year.toString()
    is Period.FinancialYear -> "FY ${period.start}–${"%02d".format((period.start + 1) % 100)}"
    is Period.AllTime -> "All time"
    is Period.Range -> when {
        period.first == period.last -> period.first.format(dayMonthYear)
        period.first.year == period.last.year -> period.first.format(dayMonth) + " – " + period.last.format(dayMonthYear)
        else -> period.first.format(dayMonthYear) + " – " + period.last.format(dayMonthYear)
    }
}

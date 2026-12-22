package dev.parsely.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.parsely.app.model.Cadence
import dev.parsely.app.model.Subscription
import dev.parsely.app.model.UiState
import dev.parsely.app.model.localDate
import dev.parsely.app.model.subscriptions
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Payments that recur every month, three months or year in the user's categories, with when the next one is due. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsScreen(state: UiState, onBack: () -> Unit, today: LocalDate = LocalDate.now()) {
    val subs = remember(state.entries, state.tags, state.categories, today) { state.subscriptions(today) }
    val active = subs.filterNot { it.mayHaveStopped(today) }
    val stopped = subs.filter { it.mayHaveStopped(today) }
    var open by rememberSaveable { mutableStateOf(setOf<String>()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Subscriptions") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
        ) {
            when {
                state.loading -> item { Hint("Loading messages…") }
                subs.isEmpty() -> item {
                    Hint("No subscriptions found. A payment shows here once it has been charged at about the same amount three times, a month or three months apart, or twice, a year apart.")
                }
            }
            if (active.isNotEmpty()) {
                item {
                    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Column(Modifier.padding(16.dp)) {
                            // Not added up: a yearly plan isn't paid by the month.
                            for ((cadence, plans) in active.groupBy { it.cadence }) {
                                val byCurrency = plans.groupBy { it.currency }.mapValues { (_, l) -> l.sumOf { it.amount } }
                                Text(cadenceLabel(cadence), style = MaterialTheme.typography.labelMedium)
                                Text(moneyMap(byCurrency), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                            }
                            Text(
                                "${active.size} subscription${if (active.size == 1) "" else "s"}, at their latest amounts",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            items(active, key = { "a" + it.key + it.currency }) { s ->
                SubscriptionCard(s, today, s.key in open) { open = if (s.key in open) open - s.key else open + s.key }
            }
            if (stopped.isNotEmpty()) {
                item {
                    Text(
                        "May have stopped",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(stopped, key = { "s" + it.key + it.currency }) { s ->
                    SubscriptionCard(s, today, s.key in open) { open = if (s.key in open) open - s.key else open + s.key }
                }
            }
        }
    }
}

@Composable
private fun SubscriptionCard(s: Subscription, today: LocalDate, open: Boolean, onToggle: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).animateContentSize()) {
        Column(Modifier.clickable(onClick = onToggle).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    s.name,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(money(s.amount, s.currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Text(
                if (s.mayHaveStopped(today)) "Last charged ${shortDate(s.last)} · none since"
                else (if (s.cadence == Cadence.MONTHLY) "" else cadenceLabel(s.cadence) + " · ") + nextLabel(s.next, today),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (open) {
                Spacer(Modifier.height(8.dp))
                s.charges.asReversed().forEach { e ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(
                            shortDate(localDate(e.sms.date)),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(money(e.txn!!.amount, e.txn.currency), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                Text(
                    "${s.charges.size} charges since ${shortDate(localDate(s.charges.first().sms.date))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun cadenceLabel(cadence: Cadence): String = when (cadence) {
    Cadence.MONTHLY -> "Every month"
    Cadence.QUARTERLY -> "Every 3 months"
    Cadence.YEARLY -> "Every year"
}

private fun nextLabel(next: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(today, next)
    return when {
        days > 1 -> "Next around ${shortDate(next)} · in $days days"
        days == 1L -> "Next around ${shortDate(next)} · tomorrow"
        days == 0L -> "Next around today"
        else -> "Expected around ${shortDate(next)} · not seen yet"
    }
}

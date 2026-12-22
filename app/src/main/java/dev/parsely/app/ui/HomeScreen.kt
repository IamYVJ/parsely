package dev.parsely.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.parsely.app.data.Category
import dev.parsely.app.model.*
import dev.parsely.app.parse.TxnType
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: UiState,
    onOpenCategory: (String) -> Unit,
    onTagSenders: () -> Unit,
    onRefresh: () -> Unit,
    onToggleCombined: (categoryId: String) -> Unit,
    onOpenCombined: () -> Unit,
    onSearch: () -> Unit,
    onLabels: () -> Unit,
    onSubscriptions: () -> Unit,
    lock: LockControl = LockControl(),
    suggestionActions: SuggestionActions = SuggestionActions(),
    backup: BackupActions = BackupActions(),
    onKeepHistory: (Boolean) -> Unit = {},
    /** Passed in so that the totals move on when the day changes with the app open. */
    today: LocalDate = LocalDate.now(),
) {
    val month = YearMonth.from(today)
    var menu by remember { mutableStateOf(false) }
    var forgetting by remember { mutableStateOf(false) }
    val bills = remember(state.entries, state.tags, state.categories, today) { state.cardBills(today) }
    val suggestions = rememberSuggestions(state)
    if (forgetting) {
        ForgetDialog(state.deletedCount, onDismiss = { forgetting = false }, onForget = { forgetting = false; onKeepHistory(false) })
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Parsely") },
                actions = {
                    // Searching needs categories to search in.
                    if (state.categories.isNotEmpty()) {
                        IconButton(onClick = onSearch) { Icon(Icons.Default.Search, contentDescription = "Search") }
                    }
                    IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, contentDescription = "Refresh") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (state.categories.isNotEmpty()) {
                                DropdownMenuItem(text = { Text("Spending by label") }, onClick = { menu = false; onLabels() })
                                DropdownMenuItem(text = { Text("Subscriptions") }, onClick = { menu = false; onSubscriptions() })
                            }
                            DropdownMenuItem(
                                text = { Text(if (lock.available || lock.enabled) "Lock with fingerprint or PIN" else "App lock needs a screen lock") },
                                enabled = lock.available || lock.enabled,
                                trailingIcon = { Checkbox(checked = lock.enabled, onCheckedChange = null) },
                                onClick = { menu = false; lock.onToggle() },
                            )
                            DropdownMenuItem(
                                text = { Text("Keep transactions of deleted messages") },
                                trailingIcon = { Checkbox(checked = state.keepHistory, onCheckedChange = null) },
                                onClick = {
                                    menu = false
                                    // Turning it off removes transactions that can't be read again, so it asks.
                                    if (state.keepHistory && state.deletedCount > 0) forgetting = true else onKeepHistory(!state.keepHistory)
                                },
                            )
                            if (state.categories.isNotEmpty()) {
                                DropdownMenuItem(text = { Text("Save a backup") }, onClick = { menu = false; backup.save() })
                            }
                            DropdownMenuItem(text = { Text("Restore a backup") }, onClick = { menu = false; backup.restore() })
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onTagSenders,
                icon = { Icon(Icons.Default.Sell, contentDescription = null) },
                text = { Text("Tag senders") },
            )
        },
    ) { padding ->
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state.categories.isEmpty() -> EmptyHome(state, suggestions, suggestionActions, Modifier.padding(padding))
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (suggestions.isNotEmpty()) {
                    item(key = "suggestions") { SuggestionsCard(state, suggestions, suggestionActions, limit = HOME_SUGGESTIONS) }
                }
                val withNew = state.sendersWithNewCards
                if (withNew.isNotEmpty()) {
                    item(key = "new-cards") { NewCardsBanner(withNew.map { it.key }, onClick = onTagSenders) }
                }
                if (bills.isNotEmpty()) {
                    item(key = "bills") { BillsCard(state, bills, today, onOpenCategory) }
                }
                item {
                    Text(
                        "This month · ${monthLabel(month)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.categories.size > 1) {
                    item(key = "combined") { CombinedCard(state, month, onToggleCombined, onOpenCombined) }
                }
                items(state.categories, key = { it.id }) { c ->
                    CategoryCard(state, c, month, onClick = { onOpenCategory(c.id) })
                }
            }
        }
    }
}

@Composable
private fun ForgetDialog(count: Int, onDismiss: () -> Unit, onForget: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove $count transaction${if (count == 1) "" else "s"}?") },
        text = { Text("Their messages were deleted from the phone, so they can't be read again.") },
        confirmButton = { TextButton(onClick = onForget) { Text("Remove") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Totals for several categories added together, e.g. every credit card. Money moved between
 * them, such as a card bill paid from savings, is left out.
 */
@Composable
private fun CombinedCard(state: UiState, month: YearMonth, onToggle: (String) -> Unit, onOpen: () -> Unit) {
    val ids = state.combined.intersect(state.categories.map { it.id }.toSet())
    val totals = remember(state.entries, state.tags, ids, month) {
        state.entriesFor(ids).filter { yearMonth(it.sms.date) == month }.totals()
    }
    Card(modifier = Modifier.fillMaxWidth().clickable(enabled = ids.isNotEmpty(), onClick = onOpen)) {
        Column(Modifier.padding(16.dp)) {
            Text("Combined", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                if (ids.isEmpty()) "Pick categories to see them added together."
                else "${ids.size} categor${if (ids.size == 1) "y" else "ies"} · ${totals.count} transaction${if (totals.count == 1) "" else "s"} this month",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.categories.forEach { c ->
                    FilterChip(selected = c.id in ids, onClick = { onToggle(c.id) }, label = { Text(c.name) })
                }
            }
            if (ids.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                SpentReceived(totals, MaterialTheme.typography.titleMedium)
                if (totals.moved.isNotEmpty()) {
                    Text(
                        "Leaves out ${moneyMap(totals.moved)} moved between them",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                RefundedNote(totals)
            }
        }
    }
}

/** Split senders with a card that is not placed in a category yet. */
@Composable
private fun NewCardsBanner(senderKeys: List<String>, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                if (senderKeys.size == 1) "New card from ${senderKeys[0]}" else "New cards from ${senderKeys.joinToString()}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Text(
                "It goes under Everything else for now. Tap to put it in a category.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

/** Suggestions shown on Home before "Show n more", so the categories stay near the top. */
private const val HOME_SUGGESTIONS = 3

@Composable
private fun EmptyHome(state: UiState, suggestions: List<SuggestionGroup>, actions: SuggestionActions, modifier: Modifier) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 32.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("No categories yet", style = MaterialTheme.typography.titleLarge)
        Text(
            if (suggestions.isEmpty()) {
                "Tap Tag senders, pick a sender such as your bank, and put it in a category like " +
                    "\"HSBC Credit Card\". Its credits and debits will show up here."
            } else {
                "Start with the banks found in your messages, or tap Tag senders to pick senders yourself."
            },
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        if (suggestions.isNotEmpty()) SuggestionsCard(state, suggestions, actions, limit = HOME_SUGGESTIONS)
    }
}

@Composable
private fun CategoryCard(state: UiState, category: Category, month: YearMonth, onClick: () -> Unit) {
    val entries = remember(state.entries, state.tags, category.id) { state.entriesFor(category.id) }
    val totals = remember(entries, month) { entries.filter { yearMonth(it.sms.date) == month }.totals() }
    val senders = remember(state.senders, state.tags, category.id) { state.sendersFor(category.id).size }
    val last = entries.firstOrNull { it.txn != null }

    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp)) {
            Text(category.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "$senders sender${if (senders == 1) "" else "s"} · ${totals.count} transaction${if (totals.count == 1) "" else "s"} this month",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            SpentReceived(totals, MaterialTheme.typography.titleMedium)
            totals.budgetUse(state.budgets[category.id])?.let {
                Spacer(Modifier.height(12.dp))
                BudgetBar(it)
            }
            if (last?.txn != null) {
                Spacer(Modifier.height(12.dp))
                val t = last.txn
                val sign = if (t.type == TxnType.DEBIT) "−" else "+"
                Text(
                    "Last: $sign${money(t.amount, t.currency)}" +
                        (t.counterparty?.let { " · $it" } ?: "") +
                        " · ${shortDateTime(last.sms.date)}",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else if (senders == 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "No senders tagged yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Each card's latest bill: what is left to pay and by when, or that it is paid. */
@Composable
private fun BillsCard(state: UiState, bills: List<CardBill>, today: LocalDate, onOpenCategory: (String) -> Unit) {
    val withSender = bills.map { it.cardKey.substringBefore('|') }.distinct().size > 1
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(
                "Card bills",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            bills.forEach { b ->
                val category = state.entries.firstOrNull { it.bill != null && it.cardKey() == b.cardKey }
                    ?.let { state.categoryOf(it) }
                BillRow(
                    label = cardLabel(b.cardKey, withSender, state::cardName),
                    bill = b,
                    today = today,
                    onClick = category?.let { { onOpenCategory(it) } },
                )
            }
        }
    }
}

@Composable
private fun BillRow(label: String, bill: CardBill, today: LocalDate, onClick: (() -> Unit)?) {
    val b = bill.bill
    val days = bill.daysLeft(today)
    val overdue = !bill.isPaid && days != null && days < 0
    val due = b.dueDate?.let { d ->
        when {
            days == null -> null
            days < 0 -> "Was due ${shortDate(d)} · ${-days} day${if (days == -1L) "" else "s"} ago"
            days == 0L -> "Due today"
            days == 1L -> "Due tomorrow"
            else -> "Due ${shortDate(d)} · in $days days"
        }
    }
    val detail = when {
        bill.isPaid -> "Paid" + (b.dueDate?.let { " · was due ${shortDate(it)}" } ?: "")
        bill.paid > 0 -> listOfNotNull("${money(bill.paid, b.currency)} paid of ${money(b.totalDue, b.currency)}", due).joinToString(" · ")
        else -> listOfNotNull(due, b.minimumDue?.let { "minimum ${money(it, b.currency)}" }).joinToString(" · ")
            .ifEmpty { "No due date in the message" }
    }
    Row(
        Modifier.fillMaxWidth().clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        if (bill.isPaid) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = creditColor(), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(money(b.totalDue, b.currency), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(money(bill.left, b.currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

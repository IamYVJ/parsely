package dev.parsely.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.parsely.app.data.Category
import dev.parsely.app.model.*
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
    onSettings: () -> Unit,
    onFaqs: () -> Unit,
    onSupport: () -> Unit,
    suggestionActions: SuggestionActions = SuggestionActions(),
    /** How much of the first load is done, from 0 to 1. */
    progress: () -> Float = { 0f },
    /** Passed in so that the totals move on when the day changes with the app open. */
    today: LocalDate = LocalDate.now(),
) {
    val month = YearMonth.from(today)
    var menu by remember { mutableStateOf(false) }
    val bills = remember(state.entries, state.tags, state.categories, today) { state.cardBills(today) }
    val suggestions = rememberSuggestions(state)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Parsely") },
                actions = {
                    // Searching needs categories to search in.
                    if (state.categories.isNotEmpty()) {
                        IconButton(onClick = onSearch) { Icon(Icons.Default.Search, contentDescription = "Search") }
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Settings") }, onClick = { menu = false; onSettings() })
                            DropdownMenuItem(text = { Text("FAQs") }, onClick = { menu = false; onFaqs() })
                            DropdownMenuItem(text = { Text("Support") }, onClick = { menu = false; onSupport() })
                            DropdownMenuItem(text = { Text("Refresh") }, onClick = { menu = false; onRefresh() })
                        }
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.loading -> LoadingBar(progress, Modifier.padding(padding))
            state.categories.isEmpty() -> EmptyHome(state, suggestions, suggestionActions, onTagSenders, Modifier.padding(padding))
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                item(key = "month") { MonthTotal(state, month, onToggleCombined, onOpenCombined) }
                val withNew = state.sendersWithNewCards
                if (withNew.isNotEmpty()) {
                    item(key = "new-cards") { NewCardsBanner(withNew.map { it.key }, onClick = onTagSenders) }
                }
                if (bills.isNotEmpty()) {
                    item(key = "bills") { BillsCard(state, bills, today, onOpenCategory) }
                }
                item(key = "categories") {
                    Column {
                        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            GroupTitle("Categories", Modifier.weight(1f))
                            TextButton(onClick = onTagSenders) { Text("Tag senders") }
                        }
                        Panel {
                            state.categories.forEach { c -> CategoryRow(state, c, month, onClick = { onOpenCategory(c.id) }) }
                        }
                    }
                }
                if (suggestions.isNotEmpty()) {
                    item(key = "suggestions") { SuggestionsCard(state, suggestions, suggestionActions, limit = HOME_SUGGESTIONS) }
                }
            }
        }
    }
}

/** Shown while the messages are first read: how far along that is. */
@Composable
private fun LoadingBar(progress: () -> Float, modifier: Modifier) {
    // Glides between steps, so the bar doesn't jump.
    val shown by animateFloatAsState(progress().coerceIn(0f, 1f), label = "loading")
    Column(
        modifier.fillMaxSize().padding(horizontal = 48.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Reading your messages…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LinearProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth(), drawStopIndicator = {})
    }
}

/**
 * What was spent this month in the categories picked, or all of them, added together. Money moved
 * between them, such as a card bill paid from savings, is left out.
 */
@Composable
private fun MonthTotal(state: UiState, month: YearMonth, onToggle: (String) -> Unit, onOpen: () -> Unit) {
    val ids = state.combinedIds
    val totals = remember(state.entries, state.tags, ids, month) {
        state.entriesFor(ids).filter { yearMonth(it.sms.date) == month }.totals()
    }
    var picking by remember { mutableStateOf(false) }
    Column {
        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable(onClick = onOpen).padding(horizontal = 4.dp, vertical = 8.dp)) {
            SpentReceived(totals, "Spent in ${monthLabel(month)}")
        }
        if (state.categories.size > 1) {
            Box {
                Pill(
                    if (ids.size == state.categories.size) "All categories" else "${ids.size} of ${state.categories.size} categories",
                    selected = false,
                    onClick = { picking = true },
                    trailingIcon = { Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
                DropdownMenu(expanded = picking, onDismissRequest = { picking = false }) {
                    state.categories.forEach { c ->
                        DropdownMenuItem(
                            text = { Text(c.name) },
                            leadingIcon = { Checkbox(checked = c.id in ids, onCheckedChange = null) },
                            // The last one stays picked: a total of nothing says nothing.
                            enabled = ids != setOf(c.id),
                            onClick = { onToggle(c.id) },
                        )
                    }
                }
            }
        }
    }
}

/** Split senders with a card that is not placed in a category yet. */
@Composable
private fun NewCardsBanner(senderKeys: List<String>, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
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
private fun EmptyHome(
    state: UiState,
    suggestions: List<SuggestionGroup>,
    actions: SuggestionActions,
    onTagSenders: () -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 32.dp, bottom = 32.dp),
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
        if (suggestions.isEmpty()) Button(onClick = onTagSenders) { Text("Tag senders") }
        else TextButton(onClick = onTagSenders) { Text("Tag senders") }
    }
}

@Composable
private fun CategoryRow(state: UiState, category: Category, month: YearMonth, onClick: () -> Unit) {
    val entries = remember(state.entries, state.tags, category.id) { state.entriesFor(category.id) }
    val totals = remember(entries, month) { entries.filter { yearMonth(it.sms.date) == month }.totals() }
    val untagged = remember(state.senders, state.tags, category.id) { state.sendersFor(category.id).isEmpty() }

    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(category.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (untagged && entries.isEmpty()) "No senders tagged yet"
                    else "${totals.count} transaction${if (totals.count == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.widthIn(max = 200.dp), horizontalAlignment = Alignment.End) {
                Text(moneyMap(totals.spent), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End)
                if (totals.received.isNotEmpty()) {
                    Text(
                        "+" + moneyMap(totals.received),
                        style = MaterialTheme.typography.bodySmall,
                        color = creditColor(),
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
        totals.budgetUse(state.budgets[category.id])?.let {
            Spacer(Modifier.height(12.dp))
            BudgetBar(it)
        }
    }
}

/** Each card's latest bill: what is left to pay and by when, or that it is paid. */
@Composable
private fun BillsCard(state: UiState, bills: List<CardBill>, today: LocalDate, onOpenCategory: (String) -> Unit) {
    val withSender = bills.map { it.cardKey.substringBefore('|') }.distinct().size > 1
    Column {
        GroupTitle("Card bills", Modifier.padding(start = 4.dp, bottom = 8.dp))
        Panel {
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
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

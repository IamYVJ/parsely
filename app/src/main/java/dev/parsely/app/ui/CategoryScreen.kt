package dev.parsely.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.parsely.app.data.Category
import dev.parsely.app.data.SenderEdit
import dev.parsely.app.data.Tags
import dev.parsely.app.parse.TxnType
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryScreen(
    state: UiState,
    /** The category shown, or null for the combined view of [categoryIds]. */
    category: Category?,
    categoryIds: Set<String>,
    onBack: () -> Unit,
    onManageSenders: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onAddCategory: (name: String) -> Category?,
    onSaveSender: (senderKey: String, edit: SenderEdit, listed: Collection<String>) -> Unit,
) {
    // Month shown, as "yyyy-MM"; null shows all time.
    var monthKey by rememberSaveable { mutableStateOf<String?>(YearMonth.now().toString()) }
    val month = monthKey?.let { YearMonth.parse(it) }
    var showOthers by rememberSaveable { mutableStateOf(false) }
    // Card or account shown; null shows them together.
    var selectedCard by rememberSaveable { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(setOf<Long>()) }
    // The card whose tag dialog is open from a transaction: sender key and account.
    var cardDialog by remember { mutableStateOf<Pair<String, String>?>(null) }

    val all = remember(state.entries, state.tags, categoryIds) { state.entriesFor(categoryIds) }
    // With more than one sender, a card is labelled with its sender too.
    val multiSender = remember(all) { all.filter { it.txn != null }.map { it.senderKey }.distinct().size > 1 }
    fun cardLabel(key: String): String = cardLabelOf(key, multiSender, state::cardName)
    // Cards and accounts in this category's transactions, most used first.
    val cards = remember(all) {
        all.filter { it.txn != null }.groupingBy { it.cardKey() }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }
    }
    val card = selectedCard?.takeIf { cards.size > 1 && it in cards }
    val inMonthAllCards = remember(all, month) { if (month == null) all else all.filter { yearMonth(it.sms.date) == month } }
    val inMonth = remember(inMonthAllCards, card) {
        if (card == null) inMonthAllCards else inMonthAllCards.filter { it.cardKey() == card }
    }
    val totals = remember(inMonth) { inMonth.totals() }
    val byCard = remember(inMonthAllCards, all, cards, card) {
        if (cards.size < 2 || card != null) emptyList()
        else cards.mapNotNull { k ->
            val t = inMonthAllCards.filter { it.cardKey() == k }.totals()
            if (t.count == 0) return@mapNotNull null
            // Entries are newest first, so the first balance is the latest.
            val latest = all.firstOrNull { it.cardKey() == k && it.txn?.balance != null }?.txn
            CardSummary(k, t, latest?.let { money(it.balance!!, it.currency) })
        }
    }
    // With one card in view, its latest available amount goes in the summary instead.
    val available = remember(all, cards, card) {
        val key = card ?: cards.singleOrNull()
        if (key == null) null
        else all.firstOrNull { it.cardKey() == key && it.txn?.balance != null }?.txn?.let { money(it.balance!!, it.currency) }
    }
    // Spending trend: the six months up to the one shown, for the card picked.
    val trendEnd = month ?: YearMonth.now()
    val trend = remember(all, card, trendEnd) {
        monthlySpent(if (card == null) all else all.filter { it.cardKey() == card }, trendEnd, 6)
    }
    val shown = remember(inMonth, showOthers) { if (showOthers) inMonth else inMonth.filter { it.txn != null } }
    val byDay = remember(shown) { shown.groupBy { localDate(it.sms.date) } }
    val senders = remember(state.senders, state.tags, categoryIds) { state.sendersFor(categoryIds) }
    val sources = remember(state.senders, state.tags, state.cardNames, categoryIds) { state.sourcesFor(categoryIds) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(category?.name ?: "Combined", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    // The combined view has nothing to rename or delete.
                    if (category != null) {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Tag senders") }, onClick = { menu = false; onManageSenders() })
                            DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; renaming = true })
                            DropdownMenuItem(text = { Text("Delete category") }, onClick = { menu = false; deleting = true })
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            item {
                MonthBar(
                    month = month,
                    onChange = { monthKey = it?.toString() },
                )
            }
            if (cards.size > 1) {
                item {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(selected = card == null, onClick = { selectedCard = null }, label = { Text("All cards") })
                        cards.forEach { k ->
                            FilterChip(selected = card == k, onClick = { selectedCard = k }, label = { Text(cardLabel(k)) })
                        }
                    }
                }
            }
            item { Summary(totals, sources, byCard.map { it.copy(key = cardLabel(it.key)) }, available) }
            if (trend.points.any { it.amount > 0 }) {
                item { TrendCard(trend) }
            }
            item {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(selected = !showOthers, onClick = { showOthers = false }, label = { Text("Transactions") })
                    FilterChip(selected = showOthers, onClick = { showOthers = true }, label = { Text("All messages") })
                }
            }
            if (state.loading) {
                item { Hint("Loading messages…") }
            } else if (senders.isEmpty()) {
                item {
                    Hint(
                        if (category == null) "Pick categories to add together on the Home screen."
                        else "No senders in this category yet. Use Tag senders in the menu to add one.",
                    )
                }
            } else if (shown.isEmpty()) {
                item {
                    Hint(
                        if (month == null) "No transactions found."
                        else "No transactions in ${monthLabel(month)}.",
                    )
                }
            }
            byDay.forEach { (day, entries) ->
                item(key = "day-$day") { DayHeader(day) }
                items(entries, key = { it.sms.id }) { e ->
                    val open = e.sms.id in expanded
                    val acct = e.account
                    // Only cards seen in transactions are listed in the tag dialog.
                    val cardAction = e.txn != null && acct != null
                    EntryRow(
                        entry = e,
                        cardName = acct?.let { state.cardName(e.senderKey, it) },
                        open = open,
                        onClick = { expanded = if (open) expanded - e.sms.id else expanded + e.sms.id },
                        onCard = if (!cardAction || acct == null) null else { { cardDialog = e.senderKey to acct } },
                    )
                }
            }
        }
    }

    cardDialog?.let { (senderKey, account) ->
        val sender = state.senders.firstOrNull { it.key == senderKey }
        if (sender != null) {
            TagDialog(
                sender = sender,
                categories = state.categories,
                saved = state.editFor(senderKey),
                newCards = state.newCards(sender),
                highlight = account,
                onDismiss = { cardDialog = null },
                onAddCategory = onAddCategory,
                onSave = { edit, listed ->
                    onSaveSender(senderKey, edit, listed)
                    cardDialog = null
                },
            )
        }
    }

    if (renaming) {
        var name by remember { mutableStateOf(category?.name ?: "") }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename category") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { onRename(name); renaming = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete ${category?.name}?") },
            text = { Text("Senders tagged to it become untagged, and cards split into it go back to their sender's category. Your messages are not touched.") },
            confirmButton = { TextButton(onClick = { deleting = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MonthBar(month: YearMonth?, onChange: (YearMonth?) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onChange((month ?: YearMonth.now()).minusMonths(1)) }) {
            Icon(Icons.Default.ChevronLeft, contentDescription = "Previous month")
        }
        Text(
            month?.let { monthLabel(it) } ?: "All time",
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
        )
        IconButton(
            onClick = { onChange((month ?: YearMonth.now()).plusMonths(1)) },
            enabled = month != null && month < YearMonth.now(),
        ) {
            Icon(Icons.Default.ChevronRight, contentDescription = "Next month")
        }
        TextButton(onClick = { onChange(if (month == null) YearMonth.now() else null) }) {
            Text(if (month == null) "By month" else "All time")
        }
    }
}

private const val NO_CARD = ""

/** The card an entry is grouped under in the card picker: sender key and account, so banks stay apart. */
private fun Entry.cardKey(): String = Tags.accountKey(senderKey, account ?: NO_CARD)

/** "Regalia", or "HDFCBK Regalia" when the category has more than one sender. */
private fun cardLabelOf(key: String, withSender: Boolean, name: (String, String) -> String): String {
    val sender = key.substringBefore('|')
    val account = key.substringAfter('|')
    val card = if (account == NO_CARD) "No card named" else name(sender, account)
    return if (withSender) "$sender $card" else card
}

/** One card's line in "By card": its key (or label, once named), totals, and latest available amount. */
private data class CardSummary(val key: String, val totals: Totals, val available: String?)

@Composable
private fun Summary(totals: Totals, sources: List<String>, byCard: List<CardSummary>, available: String?) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Spent", style = MaterialTheme.typography.labelMedium)
                    Text(moneyMap(totals.spent), style = MaterialTheme.typography.titleLarge, color = debitColor())
                }
                Column(Modifier.weight(1f)) {
                    Text("Received", style = MaterialTheme.typography.labelMedium)
                    Text(moneyMap(totals.received), style = MaterialTheme.typography.titleLarge, color = creditColor())
                }
            }
            available?.let {
                Spacer(Modifier.height(4.dp))
                Text("Available $it", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "${totals.count} transaction${if (totals.count == 1) "" else "s"}" +
                    if (sources.isNotEmpty()) " · from ${sources.joinToString()}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (totals.moved.isNotEmpty()) {
                Text(
                    "Leaves out ${moneyMap(totals.moved)} moved between these cards and accounts",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (byCard.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("By card", style = MaterialTheme.typography.labelMedium)
                byCard.forEach { (label, t, available) ->
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                            // Balance for an account, limit left for a card: the bank's own figure.
                            available?.let {
                                Text(
                                    "Available $it",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (t.spent.isNotEmpty()) {
                            Text("−" + moneyMap(t.spent), color = debitColor(), style = MaterialTheme.typography.bodyMedium)
                        }
                        if (t.received.isNotEmpty()) {
                            Spacer(Modifier.size(12.dp))
                            Text("+" + moneyMap(t.received), color = creditColor(), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayHeader(day: LocalDate) {
    Text(
        dayLabel(day),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun Hint(text: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EntryRow(entry: Entry, cardName: String?, open: Boolean, onClick: () -> Unit, onCard: (() -> Unit)?) {
    val t = entry.txn
    val color: Color = when (t?.type) {
        TxnType.DEBIT -> debitColor()
        TxnType.CREDIT -> creditColor()
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).animateContentSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(36.dp).background(color.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    when (t?.type) {
                        TxnType.DEBIT -> Icons.Default.ArrowUpward
                        TxnType.CREDIT -> Icons.Default.ArrowDownward
                        null -> Icons.Default.Sms
                    },
                    contentDescription = when (t?.type) {
                        TxnType.DEBIT -> "Debit"
                        TxnType.CREDIT -> "Credit"
                        null -> "Message"
                    },
                    tint = color,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                if (t != null) {
                    Text(
                        t.counterparty ?: if (t.type == TxnType.DEBIT) "Debit" else "Credit",
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(
                            timeOf(entry.sms.date),
                            cardName,
                            entry.senderKey,
                            if (entry.transferWith != null) "Between your accounts" else null,
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        entry.sms.body,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = if (open) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${timeOf(entry.sms.date)} · ${entry.senderKey}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (t != null) {
                Spacer(Modifier.size(8.dp))
                Text(
                    (if (t.type == TxnType.DEBIT) "−" else "+") + money(t.amount, t.currency),
                    color = color,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (open && t != null) {
            Spacer(Modifier.height(8.dp))
            t.balance?.let {
                Text(
                    "Balance / available limit after: ${money(it, t.currency)}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(4.dp))
            }
            Text(
                entry.sms.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 48.dp),
            )
        }
        if (open && onCard != null) {
            TextButton(onClick = onCard, modifier = Modifier.padding(start = 40.dp)) {
                Text("Move, name or merge ${cardName ?: "this card"}")
            }
        }
    }
}

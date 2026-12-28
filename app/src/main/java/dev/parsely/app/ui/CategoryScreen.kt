package dev.parsely.app.ui

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.parsely.app.data.Category
import dev.parsely.app.data.Correction
import dev.parsely.app.data.SenderEdit
import dev.parsely.app.data.isDeleted
import dev.parsely.app.model.*
import dev.parsely.app.parse.TxnType
import java.time.LocalDate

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
    onSetBudget: (Double?) -> Unit,
    onAddCategory: (name: String) -> Category?,
    onSaveSender: (senderKey: String, edit: SenderEdit, listed: Collection<String>) -> Unit,
    labelActions: LabelActions,
    onCorrect: (Entry, Correction?) -> Unit = { _, _ -> },
) {
    // Period shown, saved as its key; see Period.parse.
    var periodKey by rememberSaveable { mutableStateOf(Period.thisMonth().key) }
    val period = Period.parse(periodKey)
    val month = period.budgetMonth
    var showOthers by rememberSaveable { mutableStateOf(false) }
    // Merchant picked in Top merchants, as its key; null shows every transaction.
    var merchant by rememberSaveable { mutableStateOf<String?>(null) }
    // Card or account shown; null shows them together.
    var selectedCard by rememberSaveable { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var budgeting by rememberSaveable { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(setOf<Long>()) }
    // The card whose tag dialog is open from a transaction: sender key and account.
    var cardDialog by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) }
    var labelTarget by rememberSaveable(stateSaver = LabelTargetSaver) { mutableStateOf<LabelTarget?>(null) }
    // The message being corrected, by its id.
    var correcting by rememberSaveable { mutableStateOf<Long?>(null) }

    val all = remember(state.entries, state.tags, categoryIds) { state.entriesFor(categoryIds) }
    // With more than one sender, a card is labelled with its sender too.
    val multiSender = remember(all) { all.manySenders() }
    fun label(key: String): String = cardLabel(key, multiSender, state::cardName)
    // Cards and accounts in this category's transactions, most used first.
    val cards = remember(all) { all.cardKeys() }
    val card = selectedCard?.takeIf { cards.size > 1 && it in cards }
    val inMonthAllCards = remember(all, period) { all.inPeriod(period) }
    val inMonth = remember(inMonthAllCards, card) {
        if (card == null) inMonthAllCards else inMonthAllCards.filter { it.cardKey() == card }
    }
    val totals = remember(inMonth) { inMonth.totals() }
    val byCard = remember(inMonthAllCards, all, cards, card) {
        if (cards.size < 2 || card != null) emptyList() else cardSummaries(all, inMonthAllCards, cards)
    }
    // With one card in view, its latest available amount goes in the summary instead.
    val available = remember(all, cards, card) {
        (card ?: cards.singleOrNull())?.let { all.latestAvailable(it) }
    }
    // Spending trend: the six months up to the one shown, for the card picked.
    val trendEnd = period.chartEnd(LocalDate.now())
    val trend = remember(all, card, trendEnd) {
        monthlySpent(if (card == null) all else all.filter { it.cardKey() == card }, trendEnd, 6)
    }
    val merchants = remember(inMonth) { inMonth.topMerchants() }
    val picked = merchants.firstOrNull { it.key == merchant }
    val shown = remember(inMonth, showOthers, picked) {
        when {
            picked != null -> inMonth.filter { (it.txn?.type == TxnType.DEBIT || it.isMatchedRefund) && it.isMerchant(picked.key) }
            showOthers -> inMonth
            else -> inMonth.filter { it.txn != null }
        }
    }
    val byDay = remember(shown) { shown.groupBy { localDate(it.sms.date) } }
    val senders = remember(state.senders, state.tags, categoryIds) { state.sendersFor(categoryIds) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(category?.name ?: "Combined", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Export to CSV") },
                            enabled = shown.any { it.txn != null },
                            onClick = {
                                menu = false
                                shareCsv(context, exportName(category?.name ?: "Combined", periodLabel(period)), state.toCsv(shown))
                            },
                        )
                        // The combined view has nothing to rename or delete.
                        if (category != null) {
                            DropdownMenuItem(text = { Text("Tag senders") }, onClick = { menu = false; onManageSenders() })
                            DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; renaming = true })
                            DropdownMenuItem(
                                text = { Text(if (category.id in state.budgets) "Change budget" else "Set monthly budget") },
                                onClick = { menu = false; budgeting = true },
                            )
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
                PeriodBar(
                    period = period,
                    onChange = { periodKey = it.key },
                )
            }
            if (cards.size > 1) {
                item {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Pill("All cards", selected = card == null, onClick = { selectedCard = null })
                        cards.forEach { k ->
                            Pill(label(k), selected = card == k, onClick = { selectedCard = k })
                        }
                    }
                }
            }
            item {
                // A budget is per month and for the whole category.
                val budget = if (month == null || card != null || category == null) null
                else totals.budgetUse(state.budgets[category.id])
                Summary(totals, byCard, ::label, available, budget)
            }
            if (trend.points.any { it.amount > 0 }) {
                item { TrendCard(trend) }
            }
            if (merchants.isNotEmpty()) {
                item {
                    MerchantsCard(merchants, picked?.key) { k -> merchant = if (merchant == k) null else k }
                }
            }
            item {
                Row(
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (picked != null) {
                        Pill(
                            "Spent at ${picked.name}",
                            selected = true,
                            onClick = { merchant = null },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Show all", modifier = Modifier.size(18.dp)) },
                        )
                    } else {
                        Pill("Transactions", selected = !showOthers, onClick = { showOthers = false })
                        Pill("All messages", selected = showOthers, onClick = { showOthers = true })
                    }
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
                        if (period == Period.AllTime) "No transactions found."
                        else "No transactions in ${periodLabel(period)}.",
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
                        label = state.labelOf(e)?.name,
                        onLabel = e.merchantKey()?.let { k -> { labelTarget = LabelTarget(k, e.spendName ?: k) } },
                        onCorrect = { if (e.txn != null) correcting = e.sms.id else onCorrect(e, null) },
                    )
                }
            }
        }
    }

    cardDialog?.let { (senderKey, account) ->
        val sender = state.senders.firstOrNull { it.key == senderKey }
        if (sender != null) {
            key(senderKey, account) {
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
    }

    labelTarget?.let { target ->
        LabelDialogFor(target, state.labels, state.merchantLabels, labelActions, onDismiss = { labelTarget = null })
    }

    correcting?.let { id -> all.firstOrNull { it.sms.id == id } }?.let { e ->
        // Keyed, so what was typed for one message can never come back for another.
        key(e.sms.id) {
            CorrectDialog(e, onDismiss = { correcting = null }, onCorrect = { onCorrect(e, it); correcting = null })
        }
    }

    if (renaming) {
        var name by rememberSaveable { mutableStateOf(category?.name ?: "") }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename category") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, keyboardOptions = NameKeyboard) },
            confirmButton = { TextButton(onClick = { onRename(name); renaming = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }
    if (budgeting && category != null) {
        BudgetDialog(
            categoryName = category.name,
            current = state.budgets[category.id],
            onDismiss = { budgeting = false },
            onSave = { onSetBudget(it); budgeting = false },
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
private fun Summary(
    totals: Totals,
    byCard: List<CardSummary>,
    label: (cardKey: String) -> String,
    available: Money?,
    budget: BudgetUse?,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        SpentReceived(totals)
        Spacer(Modifier.height(4.dp))
        Text(
            "${totals.count} transaction${if (totals.count == 1) "" else "s"}" +
                (available?.let { " · ${money(it.amount, it.currency)} available" } ?: ""),
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
        )
        if (totals.moved.isNotEmpty()) {
            Text(
                "Leaves out ${moneyMap(totals.moved)} moved between these cards and accounts",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
        }
        RefundedNote(totals)
        budget?.let {
            Spacer(Modifier.height(16.dp))
            BudgetBar(it)
        }
    }
    if (byCard.isNotEmpty()) {
        GroupTitle("By card", Modifier.padding(start = 20.dp, top = 8.dp, bottom = 8.dp))
        Panel(Modifier.padding(horizontal = 16.dp)) {
            byCard.forEach { (key, t, cardAvailable) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(label(key), style = MaterialTheme.typography.bodyLarge)
                        // Balance for an account, limit left for a card: the bank's own figure.
                        cardAvailable?.let {
                            Text("${money(it.amount, it.currency)} available", style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                    }
                    // Stacked, so big amounts leave the card's name its width.
                    Column(horizontalAlignment = Alignment.End) {
                        Text(moneyMap(t.spent), style = MaterialTheme.typography.titleMedium)
                        if (t.received.isNotEmpty()) {
                            Text("+" + moneyMap(t.received), color = creditColor(), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DayHeader(day: LocalDate) {
    Text(
        dayLabel(day),
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun Hint(text: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * One message: a transaction with its amount, or another message's text. [extra] goes at the end of
 * the line under it, e.g. the category; [withDate] shows the date as well as the time.
 */
@Composable
internal fun EntryRow(
    entry: Entry,
    cardName: String?,
    open: Boolean,
    onClick: () -> Unit,
    onCard: (() -> Unit)?,
    extra: String? = null,
    withDate: Boolean = false,
    /** The merchant's label, shown under it. */
    label: String? = null,
    /** Opens the label picker; null when the message names no merchant. */
    onLabel: (() -> Unit)? = null,
    /** Opens the correction dialog, or counts a message marked as not a transaction again. */
    onCorrect: (() -> Unit)? = null,
) {
    val time = if (withDate) shortDateTime(entry.sms.date) else timeOf(entry.sms.date)
    val t = entry.txn
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).animateContentSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (t != null) {
                    Text(
                        t.counterparty ?: when {
                            t.type == TxnType.DEBIT -> "Debit"
                            t.refund -> entry.refundOf?.merchant ?: "Refund"
                            else -> "Credit"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(
                            time,
                            cardName ?: entry.senderKey,
                            if (entry.transferWith != null) "Between your accounts" else null,
                            refundNote(entry),
                            if (entry.correction != null) "Corrected" else null,
                            if (entry.sms.isDeleted) "Message deleted" else null,
                            label,
                            extra,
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
                        listOfNotNull(
                            time,
                            entry.senderKey,
                            when {
                                entry.correction?.ignored == true -> "Marked as not a transaction"
                                entry.sameAs != null -> "Payment counted from another message"
                                else -> null
                            },
                            extra,
                        )
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (t != null) {
                Spacer(Modifier.size(8.dp))
                Text(
                    (if (t.type == TxnType.DEBIT) "" else "+") + money(t.amount, t.currency),
                    // Read out in words, as the sign and colour alone don't say it.
                    modifier = Modifier.semantics {
                        contentDescription = (if (t.type == TxnType.DEBIT) "Spent " else "Received ") + money(t.amount, t.currency)
                    },
                    color = if (t.type == TxnType.DEBIT) MaterialTheme.colorScheme.onSurface else creditColor(),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        if (open && t != null) {
            Spacer(Modifier.height(8.dp))
            t.balance?.let {
                Text(
                    "Balance / available limit after: ${money(it, t.balanceCurrency)}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(4.dp))
            }
            Text(
                "${entry.senderKey}: ${entry.sms.body}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (open && onCorrect != null && (t != null || entry.correction?.ignored == true)) {
            TextButton(onClick = onCorrect, modifier = Modifier.offset(x = (-12).dp)) {
                Text(if (t != null) "Correct this message" else "Count it again")
            }
        }
        if (open && onLabel != null && t != null) {
            TextButton(onClick = onLabel, modifier = Modifier.offset(x = (-12).dp)) {
                Text(if (label == null) "Label ${entry.spendName}" else "Label: $label · change")
            }
        }
        if (open && onCard != null) {
            TextButton(onClick = onCard, modifier = Modifier.offset(x = (-12).dp)) {
                Text("Move, name or merge ${cardName ?: "this card"}")
            }
        }
    }
}

/** What a row says about refunds: on a refund, the purchase it is for; on a purchase, how much came back. */
internal fun refundNote(entry: Entry): String? {
    val t = entry.txn ?: return null
    entry.refundOf?.let { return "Refund of ${shortDate(localDate(it.date))} purchase" }
    if (t.refund) return "Refund"
    if (entry.refunded <= 0.0) return null
    return if (entry.refunded >= t.amount - 0.5) "Refunded" else "${money(entry.refunded, t.currency)} refunded"
}

/** Says that Spent is after refunds, when any were taken off, and how much was left over once it reached zero. */
@Composable
internal fun RefundedNote(totals: Totals) {
    if (totals.refunded.isEmpty()) return
    Text(
        "Spent is after ${moneyMap(totals.refunded)} of refunds" +
            if (totals.refundedOver.isNotEmpty()) ", ${moneyMap(totals.refundedOver)} more than was spent" else "",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

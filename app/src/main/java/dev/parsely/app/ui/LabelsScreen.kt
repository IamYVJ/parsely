package dev.parsely.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.parsely.app.data.Label
import dev.parsely.app.model.*
import java.time.YearMonth

/**
 * Spending in every category, grouped by the labels given to merchants, for a month or all time.
 * Unlabelled merchants are listed last, so they can be labelled from here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabelsScreen(
    state: UiState,
    onBack: () -> Unit,
    labelActions: LabelActions,
    onRenameLabel: (id: String, name: String) -> Unit,
    onDeleteLabel: (id: String) -> Unit,
) {
    var monthKey by rememberSaveable { mutableStateOf<String?>(YearMonth.now().toString()) }
    val month = monthKey?.let { YearMonth.parse(it) }
    var open by rememberSaveable { mutableStateOf(setOf<String>()) }
    var labelTarget by remember { mutableStateOf<LabelTarget?>(null) }
    var renaming by remember { mutableStateOf<Label?>(null) }
    var deleting by remember { mutableStateOf<Label?>(null) }

    val inCategories = remember(state.entries, state.tags) { state.entries.filter { state.categoryOf(it) != null } }
    val inPeriod = remember(inCategories, month) {
        if (month == null) inCategories else inCategories.filter { yearMonth(it.sms.date) == month }
    }
    val byLabel = remember(inPeriod, state.labels, state.merchantLabels) { state.spendingByLabel(inPeriod) }
    val total = byLabel.sumOf { it.amount }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Spending by label") },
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
            item { MonthBar(month = month, onChange = { monthKey = it?.toString() }) }
            when {
                state.loading -> item { Hint("Loading messages…") }
                byLabel.isEmpty() -> item {
                    Hint(if (month == null) "No spending found." else "No spending in ${monthLabel(month)}.")
                }
                state.labels.isEmpty() -> item {
                    Hint("Give merchants labels such as Food or Travel: tap one below, or open a transaction and choose Label.")
                }
            }
            items(byLabel, key = { it.label?.id ?: "none" }) { t ->
                val key = t.label?.id ?: "none"
                LabelCard(
                    total = t,
                    share = if (total > 0) t.amount / total else 0.0,
                    open = key in open || (t.label == null && byLabel.size == 1),
                    onToggle = { open = if (key in open) open - key else open + key },
                    onMerchant = { m -> labelTarget = LabelTarget(m.key, m.name) },
                    onRename = t.label?.let { l -> { renaming = l } },
                    onDelete = t.label?.let { l -> { deleting = l } },
                )
            }
        }
    }

    labelTarget?.let { target ->
        LabelDialogFor(target, state.labels, state.merchantLabels, labelActions, onDismiss = { labelTarget = null })
    }
    renaming?.let { l ->
        var name by remember(l) { mutableStateOf(l.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename label") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, keyboardOptions = NameKeyboard) },
            confirmButton = { TextButton(onClick = { onRenameLabel(l.id, name); renaming = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
    deleting?.let { l ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${l.name}?") },
            text = { Text("Its merchants lose the label. Your messages and categories are not touched.") },
            confirmButton = { TextButton(onClick = { onDeleteLabel(l.id); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun LabelCard(
    total: LabelTotal,
    share: Double,
    open: Boolean,
    onToggle: () -> Unit,
    onMerchant: (MerchantTotal) -> Unit,
    onRename: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    var menu by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).animateContentSize()) {
        Column(Modifier.clickable(onClick = onToggle).padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        total.label?.name ?: "No label",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (total.label == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "${total.count} transaction${if (total.count == 1) "" else "s"} · ${Math.round(share * 100)}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(money(total.amount, total.currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (onRename != null && onDelete != null) {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Label options") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename() })
                            DropdownMenuItem(text = { Text("Delete label") }, onClick = { menu = false; onDelete() })
                        }
                    }
                } else {
                    Spacer(Modifier.width(12.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier.padding(end = 12.dp).fillMaxWidth(share.toFloat().coerceIn(0.01f, 1f)).height(4.dp)
                    .background(debitColor(), RoundedCornerShape(2.dp)),
            )
            if (open) {
                Spacer(Modifier.height(8.dp))
                if (total.label == null) {
                    Text(
                        "Tap a merchant to label it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                total.merchants.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onMerchant(m) }.padding(vertical = 8.dp).padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(m.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${m.count} · ${money(m.amount, m.currency)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                val unnamed = total.count - total.merchants.sumOf { it.count }
                if (unnamed > 0) {
                    Text(
                        "$unnamed transaction${if (unnamed == 1) "" else "s"} name no merchant",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

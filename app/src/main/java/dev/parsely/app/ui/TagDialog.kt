package dev.parsely.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.parsely.app.data.AccountInfo
import dev.parsely.app.data.Cards
import dev.parsely.app.data.Category
import dev.parsely.app.data.SenderEdit
import dev.parsely.app.model.*

/** Id prefix for a category made in the tag dialog but not created yet. */
private const val PENDING_PREFIX = "pending:"

/**
 * Tags one sender: as a whole (Together) or card by card (Split by card), and names, merges
 * or separates its cards. Nothing is saved until Save, new categories included.
 *
 * @param saved the sender's saved tags, names and merges.
 * @param newCards cards of the sender not placed yet; they get a "New" badge.
 * @param highlight a card to open on, e.g. from a transaction; the dialog then opens split.
 * @param onSave the final edit, and every card the dialog listed (they stop counting as new).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TagDialog(
    sender: SenderInfo,
    categories: List<Category>,
    saved: SenderEdit,
    newCards: List<String> = emptyList(),
    highlight: String? = null,
    onDismiss: () -> Unit,
    onAddCategory: (name: String) -> Category?,
    onSave: (edit: SenderEdit, listed: Collection<String>) -> Unit,
) {
    var edit by rememberSaveable(stateSaver = SenderEditSaver) { mutableStateOf(saved) }
    var split by rememberSaveable { mutableStateOf(saved.perAccount.isNotEmpty() || highlight != null) }
    var newName by rememberSaveable { mutableStateOf("") }
    // Categories made in this dialog. They are only created on Save, and only if still picked,
    // so cancelling leaves no empty categories behind.
    var pending by rememberSaveable(stateSaver = CategoriesSaver) { mutableStateOf(listOf<Category>()) }
    val choices = categories + pending
    fun nameOf(id: String?): String? = id?.let { i -> choices.firstOrNull { it.id == i }?.name }

    // In split mode, the card a new category is being made for; "" for "Everything else".
    var creatingFor by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var merging by rememberSaveable { mutableStateOf<String?>(null) }
    var showAll by rememberSaveable { mutableStateOf(false) }

    // Cards as the edit has them: merged ones folded in, plus tagged cards no longer seen.
    val cards: List<AccountInfo> = Cards.group(sender.rawAccounts) { edit.resolve(it) }.let { seen ->
        seen + edit.perAccount.keys.filter { a -> seen.none { it.account == a } }.map { AccountInfo(it, 0, 0) }
    }
    val (main, more) = cards.partition { c ->
        val a = c.account
        c.txnCount >= Cards.MIN_TXNS || a in edit.perAccount || a in edit.names || a == highlight ||
            a in newCards || edit.mergedInto(a).isNotEmpty()
    }
    val listedCards = if (showAll) main + more else main

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tag ${sender.key}") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                if (sender.addresses.size > 1 || sender.addresses.firstOrNull() != sender.key) {
                    Text(
                        "Covers: ${sender.addresses.joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (cards.size > 1 || saved.perAccount.isNotEmpty() || highlight != null) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !split,
                            onClick = { split = false },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text("Together") }
                        SegmentedButton(
                            selected = split,
                            onClick = { split = true },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text("Split by card") }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (split) "Put each card or account in its own category."
                        else "Every card and account of ${sender.key} goes in one category.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (!split) {
                    choices.forEach { c ->
                        ChoiceRow(c.name, edit.whole == c.id && newName.isBlank()) {
                            edit = edit.copy(whole = c.id); newName = ""
                        }
                    }
                    ChoiceRow("No category", edit.whole == null && newName.isBlank()) {
                        edit = edit.copy(whole = null); newName = ""
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New category") },
                        placeholder = { Text("e.g. HSBC Credit Card") },
                        singleLine = true,
                        keyboardOptions = NameKeyboard,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (cards.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text("Cards and accounts", style = MaterialTheme.typography.labelLarge)
                    }
                }
                listedCards.forEach { c ->
                    val a = c.account
                    CardRow(
                        account = a,
                        name = edit.names[a],
                        txnCount = c.txnCount,
                        merged = edit.mergedInto(a),
                        isNew = a in newCards,
                        highlighted = a == highlight,
                        picker = if (!split) null else Picker(
                            selectedName = nameOf(edit.perAccount[a]),
                            emptyLabel = "Same as everything else",
                            choices = choices,
                            onPick = { id ->
                                edit = edit.copy(perAccount = if (id == null) edit.perAccount - a else edit.perAccount + (a to id))
                            },
                            onNew = { creatingFor = a },
                        ),
                        canMerge = cards.size > 1,
                        onRename = { renaming = a },
                        onMerge = { merging = a },
                        onSeparate = { edit = edit.separate(it) },
                    )
                }
                if (more.isNotEmpty()) {
                    TextButton(onClick = { showAll = !showAll }) {
                        Text(if (showAll) "Show fewer" else "Show ${more.size} more, seen in one transaction")
                    }
                }
                if (split) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 4.dp)) {
                        Text("Everything else", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Other cards, and messages that name none",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PickerChip(
                            Picker(
                                selectedName = nameOf(edit.whole),
                                emptyLabel = "No category",
                                choices = choices,
                                onPick = { edit = edit.copy(whole = it) },
                                onNew = { creatingFor = "" },
                            ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                // Create the pending categories that are still picked, each once.
                val created = HashMap<String, String?>()
                fun resolve(id: String?): String? {
                    val p = pending.firstOrNull { it.id == id } ?: return id
                    return created.getOrPut(p.id) { onAddCategory(p.name)?.id }
                }
                val result = if (split) {
                    edit.copy(
                        whole = resolve(edit.whole),
                        perAccount = edit.perAccount.mapNotNull { (a, id) -> resolve(id)?.let { a to it } }.toMap(),
                    )
                } else {
                    val id = if (newName.isNotBlank()) onAddCategory(newName)?.id else resolve(edit.whole)
                    edit.copy(whole = id, perAccount = emptyMap())
                }
                onSave(result, (sender.rawAccounts.map { it.account } + cards.map { it.account }).distinct())
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    creatingFor?.let { target ->
        TextDialog(
            title = if (target.isEmpty()) "New category" else "New category for ${edit.names[target] ?: target}",
            initial = "",
            placeholder = "e.g. HDFC Credit Card",
            confirm = "Add",
            onDismiss = { creatingFor = null },
            onConfirm = { name ->
                if (name.isNotBlank()) {
                    val c = Category("$PENDING_PREFIX${pending.size}", name.trim())
                    pending = pending + c
                    edit = if (target.isEmpty()) edit.copy(whole = c.id) else edit.copy(perAccount = edit.perAccount + (target to c.id))
                }
                creatingFor = null
            },
        )
    }
    renaming?.let { a ->
        TextDialog(
            title = "Name $a",
            initial = edit.names[a] ?: "",
            placeholder = "e.g. Regalia card",
            confirm = "Save",
            onDismiss = { renaming = null },
            onConfirm = { name -> edit = edit.rename(a, name); renaming = null },
        )
    }
    merging?.let { from ->
        val targets = cards.filter { it.account != from }
        var into by rememberSaveable { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { merging = null },
            title = { Text("${edit.names[from] ?: from} is the same card as…") },
            text = {
                Column {
                    Text(
                        "For a card that was replaced or reissued with a new number. Its transactions join the other card's.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    targets.forEach { t ->
                        val label = edit.names[t.account]?.let { "$it (${t.account})" } ?: t.account
                        ChoiceRow(label, into == t.account) { into = t.account }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = into != null,
                    onClick = { into?.let { edit = edit.merge(from, it) }; merging = null },
                ) { Text("Merge") }
            },
            dismissButton = { TextButton(onClick = { merging = null }) { Text("Cancel") } },
        )
    }
}

private class Picker(
    val selectedName: String?,
    val emptyLabel: String,
    val choices: List<Category>,
    val onPick: (categoryId: String?) -> Unit,
    val onNew: () -> Unit,
)

@Composable
private fun CardRow(
    account: String,
    name: String?,
    txnCount: Int,
    merged: List<String>,
    isNew: Boolean,
    highlighted: Boolean,
    picker: Picker?,
    canMerge: Boolean,
    onRename: () -> Unit,
    onMerge: () -> Unit,
    onSeparate: (String) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val bg = if (highlighted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
    Row(
        Modifier.fillMaxWidth().background(bg, RoundedCornerShape(8.dp)).padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name ?: account, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (isNew) {
                    Spacer(Modifier.size(6.dp))
                    NewBadge()
                }
            }
            Text(
                listOfNotNull(
                    if (name != null) account else null,
                    "$txnCount transaction${if (txnCount == 1) "" else "s"}",
                    if (merged.isNotEmpty()) "also ${merged.joinToString()}" else null,
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // On its own line, so a long category name never squeezes the card's details.
            picker?.let { PickerChip(it) }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Card options for $account") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(if (name == null) "Name this card" else "Rename") }, onClick = { menu = false; onRename() })
                if (canMerge) {
                    DropdownMenuItem(text = { Text("Same card as…") }, onClick = { menu = false; onMerge() })
                }
                merged.forEach { m ->
                    DropdownMenuItem(text = { Text("Separate $m") }, onClick = { menu = false; onSeparate(m) })
                }
            }
        }
    }
}

@Composable
private fun PickerChip(p: Picker) {
    var open by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { open = true },
            label = { Text(p.selectedName ?: p.emptyLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
            modifier = Modifier.widthIn(max = 240.dp),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(p.emptyLabel) }, onClick = { open = false; p.onPick(null) })
            p.choices.forEach { c ->
                DropdownMenuItem(text = { Text(c.name) }, onClick = { open = false; p.onPick(c.id) })
            }
            DropdownMenuItem(text = { Text("New category…") }, onClick = { open = false; p.onNew() })
        }
    }
}

@Composable
internal fun NewBadge() {
    Text(
        "New",
        modifier = Modifier.background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
        color = MaterialTheme.colorScheme.onTertiaryContainer,
        style = MaterialTheme.typography.labelSmall,
    )
}

@Composable
private fun TextDialog(
    title: String,
    initial: String,
    placeholder: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(placeholder) },
                singleLine = true,
                keyboardOptions = NameKeyboard,
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.size(8.dp))
        Text(label)
    }
}

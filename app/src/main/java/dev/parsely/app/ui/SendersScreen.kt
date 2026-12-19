package dev.parsely.app.ui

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.parsely.app.data.Category
import dev.parsely.app.data.Tags

private enum class SenderFilter(val label: String) {
    Banks("With transactions"),
    Untagged("Untagged"),
    All("All"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SendersScreen(
    state: UiState,
    onBack: () -> Unit,
    onSetTags: (senderKey: String, whole: String?, accounts: Map<String, String>) -> Unit,
    onAddCategory: (name: String) -> Category?,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(SenderFilter.Banks) }
    var editing by remember { mutableStateOf<SenderInfo?>(null) }

    val shown = remember(state.senders, state.tags, query, filter) {
        val q = query.trim()
        state.senders.filter { s ->
            val passFilter = when (filter) {
                SenderFilter.Banks -> s.txnCount > 0
                SenderFilter.Untagged -> !Tags.isTagged(state.tags, s.key)
                SenderFilter.All -> true
            }
            passFilter && (
                q.isEmpty() ||
                    s.key.contains(q, ignoreCase = true) ||
                    s.addresses.any { it.contains(q, ignoreCase = true) } ||
                    s.last.body.contains(q, ignoreCase = true)
                )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tag senders") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                placeholder = { Text("Search sender, number or text") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SenderFilter.entries.forEach { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                }
            }
            if (shown.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (state.loading) "Loading messages…" else "No senders match.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(shown, key = { it.key }) { s ->
                        SenderRow(s, tagLabel(state, s.key), onClick = { editing = s })
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    editing?.let { sender ->
        TagDialog(
            sender = sender,
            categories = state.categories,
            tags = state.tags,
            onDismiss = { editing = null },
            onAddCategory = onAddCategory,
            onSave = { whole, accounts ->
                onSetTags(sender.key, whole, accounts)
                editing = null
            },
        )
    }
}

/** The chip text for a sender: its category, "Split · n" when its cards go to different places, or "Tag". */
private fun tagLabel(state: UiState, senderKey: String): String {
    val split = Tags.accountTags(state.tags, senderKey)
    if (split.isNotEmpty()) {
        val ids = (split.values + listOfNotNull(state.tags[senderKey])).toSet()
        return "Split · ${ids.size}"
    }
    return state.tags[senderKey]?.let { id -> state.categories.firstOrNull { it.id == id }?.name } ?: "Tag"
}

@Composable
private fun SenderRow(s: SenderInfo, categoryName: String?, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            Box(
                Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    s.key.firstOrNull()?.uppercase() ?: "?",
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        },
        headlineContent = { Text(s.key, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Column {
                Text(
                    "${s.count} message${if (s.count == 1) "" else "s"}" +
                        (if (s.txnCount > 0) " · ${s.txnCount} transactions" else "") +
                        " · ${shortDateTime(s.last.date)}",
                    style = MaterialTheme.typography.labelSmall,
                )
                Text(s.last.body, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        },
        trailingContent = {
            AssistChip(onClick = onClick, label = { Text(categoryName ?: "Tag") })
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagDialog(
    sender: SenderInfo,
    categories: List<Category>,
    tags: Map<String, String>,
    onDismiss: () -> Unit,
    onAddCategory: (name: String) -> Category?,
    onSave: (whole: String?, accounts: Map<String, String>) -> Unit,
) {
    val savedSplit = remember(sender.key) { Tags.accountTags(tags, sender.key) }
    // Cards seen in transactions, plus any tagged before that no longer show up.
    val accounts = remember(sender, savedSplit) {
        sender.accounts.map { it.account } + savedSplit.keys.filter { a -> sender.accounts.none { it.account == a } }
    }
    val txnCounts = remember(sender) { sender.accounts.associate { it.account to it.txnCount } }

    var split by remember { mutableStateOf(savedSplit.isNotEmpty()) }
    var whole by remember { mutableStateOf(tags[sender.key]) }
    // Account to category id; an account that is missing follows [whole].
    var perAccount by remember { mutableStateOf(savedSplit) }
    var newName by remember { mutableStateOf("") }
    // In split mode, the account a new category is being made for; "" for "Everything else".
    var creatingFor by remember { mutableStateOf<String?>(null) }
    // Categories made in this dialog. They are only created on Save, and only if still picked,
    // so cancelling leaves no empty categories behind.
    var pending by remember { mutableStateOf(listOf<Category>()) }
    val choices = categories + pending

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tag ${sender.key}") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                if (sender.addresses.size > 1 || sender.addresses.firstOrNull() != sender.key) {
                    Text(
                        "Covers: ${sender.addresses.joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (accounts.size > 1 || savedSplit.isNotEmpty()) {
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
                        else "All ${accounts.size} cards and accounts (${accounts.joinToString()}) go in one category.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (!split) {
                    choices.forEach { c ->
                        ChoiceRow(c.name, whole == c.id && newName.isBlank()) { whole = c.id; newName = "" }
                    }
                    ChoiceRow("No category", whole == null && newName.isBlank()) { whole = null; newName = "" }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New category") },
                        placeholder = { Text("e.g. HSBC Credit Card") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    accounts.forEach { acct ->
                        val n = txnCounts[acct] ?: 0
                        AccountPicker(
                            title = acct,
                            subtitle = "$n transaction${if (n == 1) "" else "s"}",
                            selectedName = perAccount[acct]?.let { id -> choices.firstOrNull { it.id == id }?.name },
                            emptyLabel = "Same as everything else",
                            categories = choices,
                            onPick = { id ->
                                perAccount = if (id == null) perAccount - acct else perAccount + (acct to id)
                            },
                            onNew = { creatingFor = acct },
                        )
                    }
                    AccountPicker(
                        title = "Everything else",
                        subtitle = "Other cards, and messages that name none",
                        selectedName = whole?.let { id -> choices.firstOrNull { it.id == id }?.name },
                        emptyLabel = "No category",
                        categories = choices,
                        onPick = { whole = it },
                        onNew = { creatingFor = "" },
                    )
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
                if (split) {
                    val accounts = perAccount.mapNotNull { (acct, id) -> resolve(id)?.let { acct to it } }.toMap()
                    onSave(resolve(whole), accounts)
                } else {
                    val id = if (newName.isNotBlank()) onAddCategory(newName)?.id else resolve(whole)
                    onSave(id, emptyMap())
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    creatingFor?.let { target ->
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { creatingFor = null },
            title = { Text(if (target.isEmpty()) "New category" else "New category for $target") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("e.g. HDFC Credit Card") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) {
                        val c = Category("$PENDING_PREFIX${pending.size}", name.trim())
                        pending = pending + c
                        if (target.isEmpty()) whole = c.id else perAccount = perAccount + (target to c.id)
                    }
                    creatingFor = null
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { creatingFor = null }) { Text("Cancel") } },
        )
    }
}

/** Id prefix for a category made in the tag dialog but not created yet. */
private const val PENDING_PREFIX = "pending:"

@Composable
private fun AccountPicker(
    title: String,
    subtitle: String,
    selectedName: String?,
    emptyLabel: String,
    categories: List<Category>,
    onPick: (categoryId: String?) -> Unit,
    onNew: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            AssistChip(
                onClick = { open = true },
                label = { Text(selectedName ?: emptyLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                modifier = Modifier.widthIn(max = 160.dp),
            )
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text(emptyLabel) }, onClick = { open = false; onPick(null) })
                categories.forEach { c ->
                    DropdownMenuItem(text = { Text(c.name) }, onClick = { open = false; onPick(c.id) })
                }
                DropdownMenuItem(text = { Text("New category…") }, onClick = { open = false; onNew() })
            }
        }
    }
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

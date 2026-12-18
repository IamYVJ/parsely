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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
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
    onSetTag: (senderKey: String, categoryId: String?) -> Unit,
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
                SenderFilter.Untagged -> state.tags[s.key] == null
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
                        val categoryName = state.tags[s.key]?.let { id -> state.categories.firstOrNull { it.id == id }?.name }
                        SenderRow(s, categoryName, onClick = { editing = s })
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
            currentId = state.tags[sender.key],
            onDismiss = { editing = null },
            onSave = { categoryId, newName ->
                val id = if (newName.isNotBlank()) onAddCategory(newName)?.id else categoryId
                onSetTag(sender.key, id)
                editing = null
            },
        )
    }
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

@Composable
private fun TagDialog(
    sender: SenderInfo,
    categories: List<Category>,
    currentId: String?,
    onDismiss: () -> Unit,
    onSave: (categoryId: String?, newCategoryName: String) -> Unit,
) {
    var selected by remember { mutableStateOf(currentId) }
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tag ${sender.key}") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (sender.addresses.size > 1 || sender.addresses.firstOrNull() != sender.key) {
                    Text(
                        "Covers: ${sender.addresses.joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                categories.forEach { c ->
                    ChoiceRow(c.name, selected == c.id && newName.isBlank()) { selected = c.id; newName = "" }
                }
                ChoiceRow("No category", selected == null && newName.isBlank()) { selected = null; newName = "" }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New category") },
                    placeholder = { Text("e.g. HSBC Credit Card") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(selected, newName) }) { Text("Save") } },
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

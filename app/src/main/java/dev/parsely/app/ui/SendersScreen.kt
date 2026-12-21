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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.parsely.app.data.Category
import dev.parsely.app.data.SenderEdit
import dev.parsely.app.data.Tags
import dev.parsely.app.model.*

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
    onSaveSender: (senderKey: String, edit: SenderEdit, listed: Collection<String>) -> Unit,
    onAddCategory: (name: String) -> Category?,
    suggestionActions: SuggestionActions = SuggestionActions(),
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
                keyboardOptions = SearchKeyboard,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SenderFilter.entries.forEach { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                }
            }
            val suggestions = rememberSuggestions(state)
            if (shown.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (state.loading) "Loading messages…" else "No senders match.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (suggestions.isNotEmpty() && query.isBlank()) {
                        item(key = "suggestions") {
                            SuggestionsCard(
                                state, suggestions, suggestionActions,
                                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                otherwise = "tap a sender below",
                            )
                        }
                    }
                    items(shown, key = { it.key }) { s ->
                        SenderRow(s, tagLabel(state, s.key), hasNewCard = state.newCards(s).isNotEmpty(), onClick = { editing = s })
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
            saved = state.editFor(sender.key),
            newCards = state.newCards(sender),
            onDismiss = { editing = null },
            onAddCategory = onAddCategory,
            onSave = { edit, listed ->
                onSaveSender(sender.key, edit, listed)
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
private fun SenderRow(s: SenderInfo, categoryName: String?, hasNewCard: Boolean, onClick: () -> Unit) {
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
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.key, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (hasNewCard) {
                    Spacer(Modifier.size(6.dp))
                    NewBadge()
                }
            }
        },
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

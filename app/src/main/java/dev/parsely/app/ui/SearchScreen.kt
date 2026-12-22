package dev.parsely.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import dev.parsely.app.data.Correction
import dev.parsely.app.model.*

/** Finds transactions in every category and month by merchant, amount, card or message text. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(state: UiState, onBack: () -> Unit, labelActions: LabelActions, onCorrect: (Entry, Correction?) -> Unit = { _, _ -> }) {
    var query by rememberSaveable { mutableStateOf("") }
    var expanded by remember { mutableStateOf(setOf<Long>()) }
    var labelTarget by remember { mutableStateOf<LabelTarget?>(null) }
    var correcting by remember { mutableStateOf<Entry?>(null) }
    val results = remember(state.entries, state.tags, state.cardNames, state.categories, query) { state.search(query) }
    val totals = remember(results) { results.totals() }
    val byMonth = remember(results) { results.groupBy { yearMonth(it.sms.date) } }
    val names = remember(state.categories) { state.categories.associate { it.id to it.name } }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Search") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
                placeholder = { Text("Merchant, amount, card or text") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear") }
                    }
                },
                singleLine = true,
                keyboardOptions = SearchKeyboard,
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            )
            // Here, not above the Scaffold: its content is attached after the screen's own effects run.
            LaunchedEffect(Unit) { focus.requestFocus() }
            LazyColumn(
                contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp),
            ) {
                when {
                    state.loading -> item { Hint("Loading messages…") }
                    query.isBlank() -> item {
                        Hint("Searches the transactions in your categories, in every month. Try a merchant such as \"Swiggy\" or an amount such as 1299.")
                    }
                    results.isEmpty() -> item { Hint("No transactions match.") }
                    else -> item {
                        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Column(Modifier.padding(16.dp)) {
                                SpentReceived(totals, MaterialTheme.typography.titleMedium)
                                Text(
                                    "${results.size} match${if (results.size == 1) "" else "es"}" +
                                        if (totals.moved.isNotEmpty()) " · leaves out ${moneyMap(totals.moved)} moved between your accounts" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                RefundedNote(totals)
                            }
                        }
                    }
                }
                byMonth.forEach { (month, entries) ->
                    item(key = "month-$month") {
                        Text(
                            "${monthLabel(month)} · ${entries.size}",
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(entries, key = { it.sms.id }) { e ->
                        val open = e.sms.id in expanded
                        EntryRow(
                            entry = e,
                            cardName = e.account?.let { state.cardName(e.senderKey, it) },
                            open = open,
                            onClick = { expanded = if (open) expanded - e.sms.id else expanded + e.sms.id },
                            onCard = null,
                            extra = state.categoryOf(e)?.let { names[it] },
                            withDate = true,
                            label = state.labelOf(e)?.name,
                            onLabel = e.merchantKey()?.let { k -> { labelTarget = LabelTarget(k, e.spendName ?: k) } },
                            onCorrect = { correcting = e },
                        )
                    }
                }
            }
        }
    }
    correcting?.let { e ->
        CorrectDialog(e, onDismiss = { correcting = null }, onCorrect = { onCorrect(e, it); correcting = null })
    }
    labelTarget?.let { target ->
        LabelDialogFor(target, state.labels, state.merchantLabels, labelActions, onDismiss = { labelTarget = null })
    }
}

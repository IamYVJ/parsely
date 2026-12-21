package dev.parsely.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.parsely.app.model.SuggestionGroup
import dev.parsely.app.model.UiState
import dev.parsely.app.model.tagSuggestions
import dev.parsely.app.model.targetName

/** What a screen showing tag suggestions can do with them. */
data class SuggestionActions(
    val accept: (List<SuggestionGroup>) -> Unit = {},
    /** Hides suggestions for good: the × on one, or Not now on all. */
    val dismiss: (List<SuggestionGroup>) -> Unit = {},
)

/** [UiState.tagSuggestions], worked out again only when what they depend on changes. */
@Composable
fun rememberSuggestions(state: UiState): List<SuggestionGroup> =
    remember(state.senders, state.tags, state.categories, state.dismissedSuggestions) { state.tagSuggestions }

/** Bank senders found in the messages, each group one tap away from its category. */
@Composable
fun SuggestionsCard(
    state: UiState,
    groups: List<SuggestionGroup>,
    actions: SuggestionActions,
    modifier: Modifier = Modifier,
    /** How to tag by hand from where the card is shown. */
    otherwise: String = "use Tag senders",
    /** How many to show before "Show n more"; null shows all. */
    limit: Int? = null,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val shown = if (limit == null || expanded) groups else groups.take(limit)
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Suggested categories",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Text(
                "Found from the bank names of your senders. Add one, or $otherwise to choose yourself.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(end = 8.dp, top = 4.dp),
            )
            shown.forEachIndexed { i, g ->
                if (i > 0) HorizontalDivider(Modifier.padding(end = 8.dp))
                SuggestionRow(state, g, actions)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val hidden = groups.size - shown.size
                if (hidden > 0) TextButton(onClick = { expanded = true }) { Text("Show $hidden more") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { actions.dismiss(groups) }) { Text("Not now") }
                if (groups.size > 1) TextButton(onClick = { actions.accept(groups) }) { Text("Add all") }
            }
        }
    }
}

@Composable
private fun SuggestionRow(state: UiState, g: SuggestionGroup, actions: SuggestionActions) {
    val name = state.targetName(g)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                name + if (g.newName != null) " (new)" else "",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${g.txnCount} transaction${if (g.txnCount == 1) "" else "s"} · ${sendersLine(g.senderKeys)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Read out as "Add HDFC Bank", since every row's button says Add.
        FilledTonalButton(
            onClick = { actions.accept(listOf(g)) },
            modifier = Modifier.clearAndSetSemantics {
                contentDescription = "Add $name"
                role = Role.Button
                onClick { actions.accept(listOf(g)); true }
            },
        ) { Text("Add") }
        IconButton(onClick = { actions.dismiss(listOf(g)) }) {
            Icon(Icons.Default.Close, contentDescription = "Not $name", tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

/** "HDFCBK", "HDFCBK, HDFCBN", or "HDFCBK, HDFCBN and 3 more". */
internal fun sendersLine(keys: List<String>): String = when {
    keys.size <= 2 -> keys.joinToString()
    else -> "${keys.take(2).joinToString()} and ${keys.size - 2} more"
}

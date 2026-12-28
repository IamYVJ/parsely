package dev.parsely.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.parsely.app.data.Label
import dev.parsely.app.model.labelFor

/**
 * Picks the label of merchant [merchant] (as shown); [current] is its label id, if any. Picking one
 * saves at once: [onPick] with null takes the label away, [onNew] makes a label and gives it.
 */
@Composable
internal fun LabelDialog(
    merchant: String,
    labels: List<Label>,
    current: String?,
    onDismiss: () -> Unit,
    onPick: (labelId: String?) -> Unit,
    onNew: (name: String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Label $merchant") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(
                    "For every $merchant transaction, on every card.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                labels.forEach { l -> Choice(l.name, selected = l.id == current) { onPick(l.id) } }
                if (current != null) Choice("No label", selected = false) { onPick(null) }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("New label, e.g. Food") },
                        singleLine = true,
                        keyboardOptions = NameKeyboard,
                        keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onNew(name) }),
                    )
                    TextButton(enabled = name.isNotBlank(), onClick = { onNew(name) }) { Text("Add") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

/** What the screens need to label merchants. */
class LabelActions(
    /** Gives merchant key a label id, or with null none. */
    val set: (merchantKey: String, labelId: String?) -> Unit,
    /** Makes a label with this name and gives it to the merchant key. */
    val add: (merchantKey: String, name: String) -> Unit,
)

/** A merchant whose label is being picked: its key and its name as shown. */
data class LabelTarget(val key: String, val name: String)

/** [LabelDialog] for [target], closing once a label is picked. */
@Composable
internal fun LabelDialogFor(
    target: LabelTarget,
    labels: List<Label>,
    merchantLabels: Map<String, String>,
    actions: LabelActions,
    onDismiss: () -> Unit,
) {
    key(target.key) {
        LabelDialog(
            merchant = target.name,
            labels = labels,
            current = labelFor(merchantLabels, target.key),
            onDismiss = onDismiss,
            onPick = { actions.set(target.key, it); onDismiss() },
            onNew = { actions.add(target.key, it); onDismiss() },
        )
    }
}

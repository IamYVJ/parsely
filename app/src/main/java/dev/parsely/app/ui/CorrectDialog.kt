package dev.parsely.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.parsely.app.data.Correction
import dev.parsely.app.model.Csv
import dev.parsely.app.model.Entry
import dev.parsely.app.model.parseBudget
import dev.parsely.app.parse.TxnType

/** Corrects how [entry] was read: its direction, its amount, or that it is a transaction at all. */
@Composable
internal fun CorrectDialog(entry: Entry, onDismiss: () -> Unit, onCorrect: (Correction?) -> Unit) {
    val t = entry.txn ?: return
    val read = entry.original ?: t
    var type by remember { mutableStateOf(t.type) }
    var text by remember { mutableStateOf(Csv.amount(t.amount)) }
    val amount = parseBudget(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Correct this message") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = type == TxnType.DEBIT, onClick = { type = TxnType.DEBIT }, label = { Text("Spent") })
                    FilterChip(selected = type == TxnType.CREDIT, onClick = { type = TxnType.CREDIT }, label = { Text("Received") })
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Amount in ${t.currency}") },
                    singleLine = true,
                    isError = amount == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { onCorrect(Correction(ignored = true)) }) { Text("Not a transaction") }
                if (entry.correction != null) {
                    TextButton(onClick = { onCorrect(null) }) {
                        Text("Go back to ${if (read.type == TxnType.DEBIT) "spent" else "received"} ${money(read.amount, read.currency)}")
                    }
                }
                Text("The message itself is not changed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(enabled = amount != null, onClick = { amount?.let { onCorrect(Correction.between(read, type, it)) } }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

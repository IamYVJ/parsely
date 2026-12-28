package dev.parsely.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.parsely.app.model.BudgetUse
import dev.parsely.app.model.parseBudget

/** A bar of the budget spent, with what is left or how far over it is. */
@Composable
internal fun BudgetBar(use: BudgetUse) {
    val color = if (use.isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxWidth()) {
        LinearProgressIndicator(
            progress = { use.fraction.toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            color = color,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (use.isOver) "${money(use.over, "INR")} over the ${money(use.limit, "INR")} budget"
            else "${money(use.left, "INR")} left of ${money(use.limit, "INR")}",
            style = MaterialTheme.typography.bodySmall,
            color = if (use.isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Sets a category's monthly budget; [current] is the one set, if any. Saving null removes it. */
@Composable
internal fun BudgetDialog(categoryName: String, current: Double?, onDismiss: () -> Unit, onSave: (Double?) -> Unit) {
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val start = current?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: ""
        // Cursor at the end, to edit the amount set.
        mutableStateOf(TextFieldValue(start, TextRange(start.length)))
    }
    val text = field.text
    val amount = parseBudget(text)
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Monthly budget") },
        text = {
            Column {
                Text("Spending limit for $categoryName each month, in rupees.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = field,
                    onValueChange = { field = it },
                    modifier = Modifier.focusRequester(focus),
                    singleLine = true,
                    prefix = { Text("₹") },
                    isError = text.isNotBlank() && amount == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                )
                // Inside the dialog's content, which is attached after the dialog's own effects run.
                LaunchedEffect(Unit) { focus.requestFocus() }
            }
        },
        confirmButton = { TextButton(enabled = amount != null, onClick = { onSave(amount) }) { Text("Save") } },
        dismissButton = {
            if (current != null) TextButton(onClick = { onSave(null) }) { Text("Remove budget") }
            else TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

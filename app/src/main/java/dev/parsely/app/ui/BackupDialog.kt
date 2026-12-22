package dev.parsely.app.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import dev.parsely.app.data.Backup

/** What Home's menu needs to save and restore backups; each opens Android's file picker. */
class BackupActions(val save: () -> Unit = {}, val restore: () -> Unit = {})

sealed interface BackupEvent {
    /** Something to tell the user. */
    data class Said(val message: String) : BackupEvent

    /** A file that was checked and can be restored, once the user agrees. */
    data class Ready(val contents: Backup.Contents) : BackupEvent
}

/** Says what [contents] holds and what it replaces, before restoring it. */
@Composable
internal fun RestoreDialog(contents: Backup.Contents, replaces: Boolean, onDismiss: () -> Unit, onRestore: () -> Unit) {
    fun count(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restore this backup?") },
        text = {
            Text(
                "It has ${count(contents.categories, "category", "categories")}, ${count(contents.labels, "label", "labels")} " +
                    "and ${count(contents.corrections, "corrected message", "corrected messages")}." +
                    if (replaces) " It replaces the categories, labels, budgets and corrections you have now." else "",
            )
        },
        confirmButton = { TextButton(onClick = onRestore) { Text("Restore") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

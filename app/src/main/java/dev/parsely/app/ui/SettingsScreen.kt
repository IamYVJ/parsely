package dev.parsely.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.parsely.app.model.UiState

@Composable
fun SettingsScreen(
    state: UiState,
    onBack: () -> Unit,
    onLabels: () -> Unit,
    onSubscriptions: () -> Unit,
    lock: LockControl = LockControl(),
    backup: BackupActions = BackupActions(),
    onKeepHistory: (Boolean) -> Unit = {},
) {
    var forgetting by remember { mutableStateOf(false) }
    if (forgetting) {
        ForgetDialog(state.deletedCount, onDismiss = { forgetting = false }, onForget = { forgetting = false; onKeepHistory(false) })
    }
    MenuPage("Settings", onBack) {
        if (state.categories.isNotEmpty()) {
            SectionTitle("Spending")
            LinkRow("Spending by label", "What you spend on food, travel and other labels", onLabels)
            LinkRow("Subscriptions", "Payments that repeat, and when the next is due", onSubscriptions)
        }
        SectionTitle("Privacy")
        SwitchRow(
            title = "Lock with fingerprint or PIN",
            detail = if (lock.available || lock.enabled) "Asks when the app opens" else "Set up a screen lock on your phone first",
            checked = lock.enabled,
            enabled = lock.available || lock.enabled,
            onToggle = lock.onToggle,
        )
        SwitchRow(
            title = "Keep transactions of deleted messages",
            detail = "Saves a copy of those messages in the app",
            checked = state.keepHistory,
            // Until the messages are read it isn't known what turning it off would remove.
            enabled = !state.loading,
            // Turning it off removes transactions that can't be read again, so it asks.
            onToggle = { if (state.keepHistory && state.deletedCount > 0) forgetting = true else onKeepHistory(!state.keepHistory) },
        )
        SectionTitle("Backup")
        if (state.categories.isNotEmpty()) {
            LinkRow("Save a backup", "Your categories, labels, budgets and corrections, in a file", backup.save)
        }
        LinkRow("Restore a backup", "From a file you saved before", backup.restore)
    }
}

@Composable
private fun ForgetDialog(count: Int, onDismiss: () -> Unit, onForget: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove $count transaction${if (count == 1) "" else "s"}?") },
        text = { Text("Their messages were deleted from the phone, so they can't be read again.") },
        confirmButton = { TextButton(onClick = onForget) { Text("Remove") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A scrolling page opened from Home's menu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MenuPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(bottom = 24.dp)) { content() }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
internal fun LinkRow(title: String, detail: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(detail) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun SwitchRow(title: String, detail: String, checked: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(detail) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        modifier = Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = { onToggle() }),
    )
}

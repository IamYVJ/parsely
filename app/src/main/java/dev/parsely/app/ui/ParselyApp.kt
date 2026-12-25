package dev.parsely.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.parsely.app.data.Correction
import dev.parsely.app.model.*
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** The open screens, Home first. Saved, so turning the phone or a trip to another app doesn't lose the place. */
@Composable
internal fun rememberScreens(): SnapshotStateList<Screen> = rememberSaveable(
    saver = listSaver<SnapshotStateList<Screen>, String>(
        save = { screens -> screens.map { it.key } },
        restore = { keys -> keys.map { Screen.parse(it) }.toMutableStateList() },
    ),
) { mutableStateListOf<Screen>(Screen.Home) }

/** Today's date, kept right past midnight and on every return to the app. */
@Composable
private fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { today = LocalDate.now() }
    LaunchedEffect(Unit) {
        while (true) {
            val now = LocalDateTime.now()
            delay(Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMillis() + 1000)
            today = LocalDate.now()
        }
    }
    return today
}

@Composable
fun ParselyApp(
    hasSmsPermission: () -> Boolean,
    vm: AppViewModel = viewModel(),
    lock: LockControl = LockControl(),
    backup: BackupActions = BackupActions(),
) {
    var granted by remember { mutableStateOf(hasSmsPermission()) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        asked = true
        if (it) vm.load()
    }

    // Re-check on every return to the app: new SMS may have arrived, or the
    // permission may have been granted from system settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = hasSmsPermission()
        if (granted) vm.load()
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (!granted) {
            PermissionScreen(
                askedBefore = asked,
                onRequest = { launcher.launch(Manifest.permission.READ_SMS) },
            )
            return@Surface
        }

        val state by vm.state.collectAsStateWithLifecycle()
        val progress by vm.progress.collectAsStateWithLifecycle()
        val stack = rememberScreens()
        val today = rememberToday()
        fun push(s: Screen) = stack.add(s)
        fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
        BackHandler(enabled = stack.size > 1) { pop() }
        val labelActions = remember(vm) { LabelActions(set = vm::setMerchantLabel, add = vm::addLabelFor) }
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        // Every change from a suggestion can be undone from the bar at the bottom.
        fun offerUndo(message: String, undo: () -> Unit) {
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                val r = snackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Long)
                if (r == SnackbarResult.ActionPerformed) undo()
            }
        }
        val onCorrect = { e: Entry, c: Correction? ->
            val before = vm.correct(e, c)
            val done = when {
                c == null -> "Back to how the message was read"
                c.ignored -> "Marked as not a transaction"
                else -> "Message corrected"
            }
            offerUndo(done) { vm.undoCorrect(before) }
        }
        val suggestionActions = remember(vm) {
            SuggestionActions(
                accept = { groups ->
                    val before = vm.acceptSuggestions(groups)
                    val n = groups.sumOf { it.items.size }
                    offerUndo("Tagged $n sender${if (n == 1) "" else "s"}") { vm.undoSuggestions(before) }
                },
                dismiss = { groups ->
                    val before = vm.dismissSuggestions(groups)
                    offerUndo(if (groups.size == 1) "Suggestion hidden" else "${groups.size} suggestions hidden") { vm.undoDismiss(before) }
                },
            )
        }

        when (val screen = stack.last()) {
            Screen.Home -> HomeScreen(
                state = state,
                onOpenCategory = { push(Screen.CategoryDetail(it)) },
                onTagSenders = { push(Screen.Senders) },
                onRefresh = vm::load,
                onToggleCombined = vm::toggleCombined,
                onOpenCombined = { push(Screen.Combined) },
                onSearch = { push(Screen.Search) },
                onSettings = { push(Screen.Settings) },
                onFaqs = { push(Screen.Faqs) },
                onSupport = { push(Screen.Support) },
                suggestionActions = suggestionActions,
                progress = { progress },
                today = today,
            )
            Screen.Settings -> SettingsScreen(
                state = state,
                onBack = ::pop,
                onLabels = { push(Screen.Labels) },
                onSubscriptions = { push(Screen.Subscriptions) },
                lock = lock,
                backup = backup,
                onKeepHistory = vm::setKeepHistory,
            )
            Screen.Faqs -> FaqsScreen(onBack = ::pop)
            Screen.Support -> SupportScreen(onBack = ::pop)
            Screen.Subscriptions -> SubscriptionsScreen(state = state, onBack = ::pop, today = today)
            Screen.Search -> SearchScreen(state = state, onBack = ::pop, labelActions = labelActions, onCorrect = onCorrect)
            Screen.Labels -> LabelsScreen(
                state = state,
                onBack = ::pop,
                labelActions = labelActions,
                onRenameLabel = vm::renameLabel,
                onDeleteLabel = vm::deleteLabel,
            )
            Screen.Senders -> SendersScreen(
                state = state,
                onBack = ::pop,
                onSaveSender = vm::saveSender,
                onAddCategory = vm::addCategory,
                suggestionActions = suggestionActions,
            )
            Screen.Combined -> CategoryScreen(
                state = state,
                category = null,
                categoryIds = state.combinedIds,
                onBack = ::pop,
                onManageSenders = { push(Screen.Senders) },
                onRename = {},
                onDelete = {},
                onSetBudget = {},
                onAddCategory = vm::addCategory,
                onSaveSender = vm::saveSender,
                labelActions = labelActions,
                onCorrect = onCorrect,
            )
            is Screen.CategoryDetail -> {
                val category = state.categories.firstOrNull { it.id == screen.id }
                if (category == null) {
                    // Deleted: go back.
                    LaunchedEffect(screen) { pop() }
                } else {
                    CategoryScreen(
                        state = state,
                        category = category,
                        categoryIds = setOf(category.id),
                        onBack = ::pop,
                        onManageSenders = { push(Screen.Senders) },
                        onRename = { vm.renameCategory(category.id, it) },
                        onDelete = { vm.deleteCategory(category.id) },
                        onSetBudget = { vm.setBudget(category.id, it) },
                        onAddCategory = vm::addCategory,
                        onSaveSender = vm::saveSender,
                        labelActions = labelActions,
                        onCorrect = onCorrect,
                    )
                }
            }
        }
        val backupEvent by vm.backup.collectAsStateWithLifecycle()
        when (val event = backupEvent) {
            null -> Unit
            is BackupEvent.Said -> LaunchedEffect(event) {
                // In the app's own scope: clearing the event ends this effect.
                scope.launch { snackbar.showSnackbar(event.message, duration = SnackbarDuration.Long) }
                vm.backupShown()
            }
            is BackupEvent.Ready -> RestoreDialog(
                contents = event.contents,
                replaces = state.categories.isNotEmpty(),
                onDismiss = vm::backupShown,
                onRestore = {
                    vm.backupShown()
                    val before = vm.restoreBackup(event.contents.setup)
                    offerUndo("Backup restored") { vm.restoreBackup(before) }
                },
            )
        }
        // Above every screen, so Undo stays reachable after the suggestions it undoes are gone.
        SnackbarHost(
            snackbar,
            Modifier.fillMaxSize().navigationBarsPadding().padding(16.dp).wrapContentHeight(Alignment.Bottom),
        )
    }
}

@Composable
private fun PermissionScreen(askedBefore: Boolean, onRequest: () -> Unit) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Parsely needs to read your SMS", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            "It reads bank and card messages to show your credits and debits by category. " +
                "Messages never leave your phone: the app has no internet access.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRequest) { Text("Allow SMS access") }
        if (askedBefore) {
            TextButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            }) { Text("Open app settings") }
        }
    }
}

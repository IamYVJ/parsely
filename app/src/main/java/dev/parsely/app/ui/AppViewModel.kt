package dev.parsely.app.ui

import android.app.Application
import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.parsely.app.data.AccountInfo
import dev.parsely.app.data.Backup
import dev.parsely.app.data.BackupException
import dev.parsely.app.data.Cards
import dev.parsely.app.data.Category
import dev.parsely.app.data.Correction
import dev.parsely.app.data.HistoryStore
import dev.parsely.app.data.SenderEdit
import dev.parsely.app.data.Sms
import dev.parsely.app.data.SmsRepository
import dev.parsely.app.data.TagStore
import dev.parsely.app.data.Tags
import dev.parsely.app.data.withSaved
import dev.parsely.app.parse.Bill
import dev.parsely.app.parse.BillParser
import dev.parsely.app.parse.SenderKey
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TransactionParser
import dev.parsely.app.model.Entry
import dev.parsely.app.model.linkEntries
import dev.parsely.app.model.SenderInfo
import dev.parsely.app.model.SuggestionGroup
import dev.parsely.app.model.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val sms = SmsRepository(app)
    private val store = TagStore(app)
    private val history = HistoryStore(app)

    // So that turning the history off can't be overtaken by messages being saved.
    private val historyLock = Mutex()

    private val _state = MutableStateFlow(
        UiState(
            categories = store.categories(),
            tags = store.tags(),
            cardNames = store.cardNames(),
            aliases = store.aliases(),
            knownCards = store.knownCards(),
            combined = store.combined(),
            budgets = store.budgets(),
            labels = store.labels(),
            merchantLabels = store.merchantLabels(),
            dismissedSuggestions = store.dismissedSuggestions(),
            corrections = store.corrections(),
            keepHistory = store.keepHistory(),
        ),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(0f)

    /** How much of the first load is done, from 0 to 1. Apart from [state], so a step redraws only the bar. */
    val progress: StateFlow<Float> = _progress.asStateFlow()

    /** Two loads can overlap at the start, so the bar only ever moves forward, and in whole percents. */
    private fun report(done: Float) {
        if (_state.value.loading) _progress.update { if (done - it >= 0.01f) done else it }
    }

    // Parsing is the slow part, so each message is parsed once.
    private val parsed = HashMap<Long, Transaction?>()
    private val bills = HashMap<Long, Bill?>()
    private var inbox: List<Sms> = emptyList()

    fun load() {
        viewModelScope.launch {
            val read = sms.inbox { report(it * READ_SHARE) }
            inbox = withContext(Dispatchers.IO) { if (store.keepHistory()) withSaved(read, savedMessages()) else read }
            rebuild()
        }
    }

    // Keys saved since the app opened, so each message is written once.
    private val savedKeys = HashSet<String>()

    private suspend fun saveHistory() = withContext(Dispatchers.IO) {
        historyLock.withLock {
            if (!store.keepHistory()) return@withLock
            val new = _state.value.messagesToKeep().filter { it.key !in savedKeys }
            try {
                history.add(new)
                new.mapTo(savedKeys) { it.key }
            } catch (e: SQLiteException) {
                // A full phone, say. They are tried again at the next change or start.
            }
        }
    }

    /** What was saved, or nothing if it can't be read: the inbox still shows then. */
    private fun savedMessages(): List<Sms> = try {
        history.all()
    } catch (e: SQLiteException) {
        emptyList()
    }

    /** Keeps transactions after their message is deleted, or stops and removes the ones kept. */
    fun setKeepHistory(on: Boolean) {
        store.setKeepHistory(on)
        refreshTags()
        if (on) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                historyLock.withLock {
                    history.clear()
                    savedKeys.clear()
                }
            }
            load()
        }
    }

    /** Rebuilds entries from the last inbox read, e.g. after cards were merged. */
    private suspend fun rebuild() {
        val aliases = _state.value.aliases
        val corrections = _state.value.corrections
        val (entries, senders) = withContext(Dispatchers.Default) { build(inbox, aliases, corrections) }
        _state.update { it.copy(loading = false, entries = entries, senders = senders) }
        saveHistory()
    }

    private fun build(
        inbox: List<Sms>,
        aliases: Map<String, String>,
        corrections: Map<String, Correction>,
    ): Pair<List<Entry>, List<SenderInfo>> {
        // Raw card per message, before merges.
        val raw = HashMap<Long, String?>()
        val entries = inbox.mapIndexed { i, m ->
            report(READ_SHARE + (LINK_START - READ_SHARE) * (i + 1) / inbox.size)
            val key = SenderKey.of(m.address)
            val txn = synchronized(parsed) {
                if (parsed.containsKey(m.id)) parsed[m.id]
                else TransactionParser.parse(m.body, key).also { parsed[m.id] = it }
            }
            val bill = if (txn != null) null else synchronized(bills) {
                if (bills.containsKey(m.id)) bills[m.id]
                else BillParser.parse(m.body, key, m.date).also { bills[m.id] = it }
            }
            val acct = txn?.account ?: bill?.account ?: TransactionParser.accountOf(m.body, key)
            raw[m.id] = acct
            Entry(m, key, acct?.let { Cards.resolve(aliases, key, it) }, txn, bill = bill)
        }
        val linked = linkEntries(entries, corrections)
        return linked to senders(linked, raw, aliases)
    }

    private fun senders(entries: List<Entry>, raw: Map<Long, String?>, aliases: Map<String, String>): List<SenderInfo> {
        return entries.groupBy { it.senderKey }.map { (key, list) ->
            val rawAccounts = list.mapNotNull { e -> raw[e.sms.id]?.let { it to e } }.groupBy({ it.first }, { it.second })
                .map { (acct, es) -> AccountInfo(acct, es.size, es.count { it.txn != null }) }
                // An account that only shows up outside transactions is usually a misread number.
                .filter { it.txnCount > 0 }
                .sortedByDescending { it.txnCount }
            SenderInfo(
                key = key,
                addresses = list.map { it.sms.address }.distinct(),
                count = list.size,
                txnCount = list.count { it.txn != null },
                last = list.first().sms, // inbox is newest first
                accounts = Cards.group(rawAccounts) { Cards.resolve(aliases, key, it) },
                rawAccounts = rawAccounts,
            )
        }.sortedByDescending { it.last.date }
    }

    fun addCategory(name: String): Category? {
        if (name.isBlank()) return null
        val c = store.addCategory(name)
        refreshTags()
        return c
    }

    fun renameCategory(id: String, name: String) {
        if (name.isBlank()) return
        store.renameCategory(id, name)
        refreshTags()
    }

    fun deleteCategory(id: String) {
        store.deleteCategory(id)
        refreshTags()
    }

    /** Saves the tag dialog's changes for [senderKey]; [listed] are the cards it showed. */
    fun saveSender(senderKey: String, edit: SenderEdit, listed: Collection<String>) {
        val mergesChanged = edit.aliases != _state.value.editFor(senderKey).aliases
        store.saveSender(senderKey, edit, listed)
        refreshTags()
        if (mergesChanged) viewModelScope.launch { rebuild() }
    }

    /**
     * Tags every sender of [groups] with its suggested category, making any new one (or reusing a
     * category of that name). Returns what [undo] needs to put things back as they were.
     */
    fun acceptSuggestions(groups: List<SuggestionGroup>): Map<String, String?> {
        val before = store.taggingSnapshot()
        val senders = _state.value.senders.associateBy { it.key }
        for (g in groups) {
            val id = g.categoryId ?: g.newName?.let { name ->
                store.categories().firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }?.id
                    ?: store.addCategory(name).id
            } ?: continue
            for (key in g.senderKeys) {
                val s = senders[key] ?: continue
                // Starts from what is saved, so card names and merges stay.
                store.saveSender(key, _state.value.editFor(key).copy(whole = id), s.accounts.map { it.account })
            }
        }
        refreshTags()
        return before
    }

    fun undoSuggestions(snapshot: Map<String, String?>) {
        store.restoreTagging(snapshot)
        refreshTags()
    }

    /** Hides [groups] for good; returns what [undoDismiss] needs to bring them back. */
    fun dismissSuggestions(groups: List<SuggestionGroup>): Set<String> {
        val before = store.dismissedSuggestions()
        store.dismissSuggestions(groups.flatMap { g -> g.items.map { it.dismissKey } })
        refreshTags()
        return before
    }

    fun undoDismiss(before: Set<String>) {
        store.setDismissedSuggestions(before)
        refreshTags()
    }

    private fun refreshTags() {
        _state.update {
            it.copy(
                categories = store.categories(),
                tags = store.tags(),
                cardNames = store.cardNames(),
                aliases = store.aliases(),
                knownCards = store.knownCards(),
                combined = store.combined(),
                budgets = store.budgets(),
                labels = store.labels(),
                merchantLabels = store.merchantLabels(),
                dismissedSuggestions = store.dismissedSuggestions(),
                corrections = store.corrections(),
                keepHistory = store.keepHistory(),
            )
        }
        // A sender that was just tagged has transactions to keep.
        viewModelScope.launch { saveHistory() }
    }

    /** Sets, or with null removes, the monthly spending limit of [categoryId]. */
    fun setBudget(categoryId: String, amount: Double?) {
        store.setBudget(categoryId, amount)
        refreshTags()
    }

    private val _backup = MutableStateFlow<BackupEvent?>(null)

    /** What came of the last backup or restore, until it has been shown. */
    val backup: StateFlow<BackupEvent?> = _backup.asStateFlow()

    fun backupShown() { _backup.value = null }

    /** Writes a backup to the file the user picked. */
    fun saveBackup(uri: Uri) {
        viewModelScope.launch {
            _backup.value = try {
                val text = Backup.write(store.setupSnapshot())
                withContext(Dispatchers.IO) { Backup.save(getApplication(), uri, text) }
                BackupEvent.Said("Backup saved")
            } catch (e: Exception) {
                BackupEvent.Said("The backup couldn't be saved there. Try another folder.")
            }
        }
    }

    /** Reads and checks the file the user picked; restoring it waits for [restoreBackup]. */
    fun openBackup(uri: Uri) {
        viewModelScope.launch {
            _backup.value = try {
                BackupEvent.Ready(withContext(Dispatchers.IO) { Backup.read(Backup.load(getApplication(), uri)) })
            } catch (e: BackupException) {
                BackupEvent.Said(e.message!!)
            } catch (e: Exception) {
                BackupEvent.Said("That file couldn't be opened.")
            }
        }
    }

    /** Replaces what is set up with [setup]; returns what it was, to put back the same way. */
    fun restoreBackup(setup: Map<String, String?>): Map<String, String?> {
        val before = store.setupSnapshot()
        store.restoreSetup(setup)
        refreshTags()
        viewModelScope.launch { rebuild() }
        return before
    }

    /** Corrects how [e] was read, or with null goes back to it; returns what [undoCorrect] needs. */
    fun correct(e: Entry, c: Correction?): Map<String, Correction> {
        val before = store.corrections()
        undoCorrect(_state.value.correctionsWith(e, c))
        return before
    }

    fun undoCorrect(corrections: Map<String, Correction>) {
        store.setCorrections(corrections)
        refreshTags()
        viewModelScope.launch { rebuild() }
    }

    /** Gives merchant [merchantKey] label [labelId], or with null none. */
    fun setMerchantLabel(merchantKey: String, labelId: String?) {
        store.setMerchantLabel(merchantKey, labelId)
        refreshTags()
    }

    /** Makes a label named [name] and gives it to merchant [merchantKey]. */
    fun addLabelFor(merchantKey: String, name: String) {
        if (name.isBlank()) return
        store.setMerchantLabel(merchantKey, store.addLabel(name).id)
        refreshTags()
    }

    fun renameLabel(id: String, name: String) {
        if (name.isBlank()) return
        store.renameLabel(id, name)
        refreshTags()
    }

    fun deleteLabel(id: String) {
        store.deleteLabel(id)
        refreshTags()
    }

    /** Adds [categoryId] to, or takes it out of, the combined view on Home. */
    fun toggleCombined(categoryId: String) {
        val now = store.combined()
        store.setCombined(if (categoryId in now) now - categoryId else now + categoryId)
        refreshTags()
    }

    private companion object {
        /** Where on the loading bar reading the inbox ends and parsing starts. */
        const val READ_SHARE = 0.3f

        /** Where parsing ends; matching transfers and refunds is the rest. */
        const val LINK_START = 0.95f
    }
}

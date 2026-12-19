package dev.parsely.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.parsely.app.data.Category
import dev.parsely.app.data.Sms
import dev.parsely.app.data.SmsRepository
import dev.parsely.app.data.TagStore
import dev.parsely.app.data.Tags
import dev.parsely.app.parse.SenderKey
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TransactionParser
import dev.parsely.app.parse.TxnType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One message with its sender key, the card or account it is about (if it names one),
 * and, if it is one, the transaction in it.
 */
data class Entry(val sms: Sms, val senderKey: String, val account: String?, val txn: Transaction?)

/** A card or account seen in a sender's messages. */
data class AccountInfo(val account: String, val count: Int, val txnCount: Int)

data class SenderInfo(
    val key: String,
    /** The raw sender names seen for this key, e.g. "AD-HSBCIN", "VM-HSBCIN-S". */
    val addresses: List<String>,
    val count: Int,
    val txnCount: Int,
    val last: Sms,
    /** Cards and accounts named in this sender's transactions, most used first. */
    val accounts: List<AccountInfo>,
)

data class UiState(
    val loading: Boolean = true,
    val entries: List<Entry> = emptyList(),
    val senders: List<SenderInfo> = emptyList(),
    val categories: List<Category> = emptyList(),
    /** Tag key to category id; see [Tags]. */
    val tags: Map<String, String> = emptyMap(),
) {
    fun categoryOf(e: Entry): String? = Tags.categoryOf(tags, e.senderKey, e.account)

    fun entriesFor(categoryId: String): List<Entry> =
        entries.filter { categoryOf(it) == categoryId }

    fun sendersFor(categoryId: String): List<SenderInfo> =
        senders.filter { Tags.senderIn(tags, it.key, categoryId) }

    /** What feeds a category, e.g. "HSBCIN", "HDFCBK XX1234". */
    fun sourcesFor(categoryId: String): List<String> = sendersFor(categoryId).flatMap { s ->
        val whole = if (tags[s.key] == categoryId) listOf(s.key) else emptyList()
        whole + Tags.accountTags(tags, s.key).filterValues { it == categoryId }.keys.sorted().map { "${s.key} $it" }
    }
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val sms = SmsRepository(app)
    private val store = TagStore(app)

    private val _state = MutableStateFlow(UiState(categories = store.categories(), tags = store.tags()))
    val state: StateFlow<UiState> = _state.asStateFlow()

    // Parsing is the slow part, so each message is parsed once.
    private val parsed = HashMap<Long, Transaction?>()

    fun load() {
        viewModelScope.launch {
            val inbox = sms.inbox()
            val (entries, senders) = withContext(Dispatchers.Default) { build(inbox) }
            _state.update { it.copy(loading = false, entries = entries, senders = senders) }
        }
    }

    private fun build(inbox: List<Sms>): Pair<List<Entry>, List<SenderInfo>> {
        val entries = inbox.map { m ->
            val txn = synchronized(parsed) {
                if (parsed.containsKey(m.id)) parsed[m.id]
                else TransactionParser.parse(m.body).also { parsed[m.id] = it }
            }
            Entry(m, SenderKey.of(m.address), txn?.account ?: TransactionParser.accountOf(m.body), txn)
        }
        val senders = entries.groupBy { it.senderKey }.map { (key, list) ->
            SenderInfo(
                key = key,
                addresses = list.map { it.sms.address }.distinct(),
                count = list.size,
                txnCount = list.count { it.txn != null },
                last = list.first().sms, // inbox is newest first
                accounts = list.filter { it.account != null }.groupBy { it.account!! }
                    .map { (acct, es) -> AccountInfo(acct, es.size, es.count { it.txn != null }) }
                    // An account that only shows up outside transactions is usually a misread number.
                    .filter { it.txnCount > 0 }
                    .sortedByDescending { it.txnCount },
            )
        }.sortedByDescending { it.last.date }
        return entries to senders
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

    /** Tags [senderKey] as a whole with [whole], and the given cards or accounts with their own category. */
    fun setSenderTags(senderKey: String, whole: String?, accounts: Map<String, String> = emptyMap()) {
        store.setSenderTags(senderKey, whole, accounts)
        refreshTags()
    }

    private fun refreshTags() {
        _state.update { it.copy(categories = store.categories(), tags = store.tags()) }
    }
}

data class Totals(val spent: Map<String, Double>, val received: Map<String, Double>, val count: Int)

fun List<Entry>.totals(): Totals {
    val spent = HashMap<String, Double>()
    val received = HashMap<String, Double>()
    var count = 0
    for (e in this) {
        val t = e.txn ?: continue
        count++
        val bucket = if (t.type == TxnType.DEBIT) spent else received
        bucket[t.currency] = (bucket[t.currency] ?: 0.0) + t.amount
    }
    return Totals(spent, received, count)
}

package dev.parsely.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.parsely.app.data.Category
import dev.parsely.app.data.Sms
import dev.parsely.app.data.SmsRepository
import dev.parsely.app.data.TagStore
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

/** One message with its sender key and, if it is one, the transaction in it. */
data class Entry(val sms: Sms, val senderKey: String, val txn: Transaction?)

data class SenderInfo(
    val key: String,
    /** The raw sender names seen for this key, e.g. "AD-HSBCIN", "VM-HSBCIN-S". */
    val addresses: List<String>,
    val count: Int,
    val txnCount: Int,
    val last: Sms,
)

data class UiState(
    val loading: Boolean = true,
    val entries: List<Entry> = emptyList(),
    val senders: List<SenderInfo> = emptyList(),
    val categories: List<Category> = emptyList(),
    /** Sender key to category id. */
    val tags: Map<String, String> = emptyMap(),
) {
    fun entriesFor(categoryId: String): List<Entry> =
        entries.filter { tags[it.senderKey] == categoryId }

    fun sendersFor(categoryId: String): List<SenderInfo> =
        senders.filter { tags[it.key] == categoryId }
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
            Entry(m, SenderKey.of(m.address), txn)
        }
        val senders = entries.groupBy { it.senderKey }.map { (key, list) ->
            SenderInfo(
                key = key,
                addresses = list.map { it.sms.address }.distinct(),
                count = list.size,
                txnCount = list.count { it.txn != null },
                last = list.first().sms, // inbox is newest first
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

    fun setTag(senderKey: String, categoryId: String?) {
        store.setTag(senderKey, categoryId)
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

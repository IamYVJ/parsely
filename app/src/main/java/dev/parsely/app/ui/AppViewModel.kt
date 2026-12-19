package dev.parsely.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.parsely.app.data.AccountInfo
import dev.parsely.app.data.Cards
import dev.parsely.app.data.Category
import dev.parsely.app.data.SenderEdit
import dev.parsely.app.data.Sms
import dev.parsely.app.data.SmsRepository
import dev.parsely.app.data.TagStore
import dev.parsely.app.data.Tags
import dev.parsely.app.parse.SenderKey
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TransactionParser
import dev.parsely.app.parse.TransferCandidate
import dev.parsely.app.parse.Transfers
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
data class Entry(
    val sms: Sms,
    val senderKey: String,
    /** The card or account, after merges: a reissued card reads as the card it was merged into. */
    val account: String?,
    val txn: Transaction?,
    /** The other side, when this looks like money moved between the user's own accounts; see [Transfers]. */
    val transferWith: Long? = null,
)

data class SenderInfo(
    val key: String,
    /** The raw sender names seen for this key, e.g. "AD-HSBCIN", "VM-HSBCIN-S". */
    val addresses: List<String>,
    val count: Int,
    val txnCount: Int,
    val last: Sms,
    /** Cards and accounts named in this sender's transactions, after merges, most used first. */
    val accounts: List<AccountInfo>,
    /** The same before merges, so the tag dialog can show and undo them. */
    val rawAccounts: List<AccountInfo>,
)

data class UiState(
    val loading: Boolean = true,
    val entries: List<Entry> = emptyList(),
    val senders: List<SenderInfo> = emptyList(),
    val categories: List<Category> = emptyList(),
    /** Tag key to category id; see [Tags]. */
    val tags: Map<String, String> = emptyMap(),
    /** Card key to name; see [Cards]. */
    val cardNames: Map<String, String> = emptyMap(),
    /** Card key of a merged card to the account it was merged into. */
    val aliases: Map<String, String> = emptyMap(),
    /** Card keys the user has already seen in the tag dialog. */
    val knownCards: Set<String> = emptySet(),
    /** Categories picked for the combined view on Home. */
    val combined: Set<String> = emptySet(),
) {
    fun cardName(senderKey: String, account: String): String = Cards.nameOf(cardNames, senderKey, account)

    /** Cards of a split sender that are not placed in a category yet. */
    fun newCards(s: SenderInfo): List<String> = Cards.newCards(tags, knownCards, s.key, s.accounts)

    val sendersWithNewCards: List<SenderInfo> get() = senders.filter { newCards(it).isNotEmpty() }

    /** The saved state of [senderKey], as the tag dialog starts from. */
    fun editFor(senderKey: String): SenderEdit = SenderEdit(
        whole = tags[senderKey],
        perAccount = Tags.accountTags(tags, senderKey),
        names = Cards.forSender(cardNames, senderKey),
        aliases = Cards.forSender(aliases, senderKey),
    )

    fun categoryOf(e: Entry): String? = Tags.categoryOf(tags, e.senderKey, e.account)

    fun entriesFor(categoryId: String): List<Entry> = entriesFor(setOf(categoryId))

    /** Entries in any of [categoryIds]. Each entry is in one category, so none is counted twice. */
    fun entriesFor(categoryIds: Set<String>): List<Entry> =
        entries.filter { categoryOf(it) in categoryIds }

    fun sendersFor(categoryId: String): List<SenderInfo> = sendersFor(setOf(categoryId))

    fun sendersFor(categoryIds: Set<String>): List<SenderInfo> =
        senders.filter { s -> categoryIds.any { Tags.senderIn(tags, s.key, it) } }

    /** What feeds these categories, e.g. "HSBCIN", "HDFCBK Regalia". */
    fun sourcesFor(categoryIds: Set<String>): List<String> = sendersFor(categoryIds).flatMap { s ->
        val whole = if (tags[s.key] in categoryIds) listOf(s.key) else emptyList()
        whole + Tags.accountTags(tags, s.key).filterValues { it in categoryIds }.keys.sorted()
            .map { "${s.key} ${cardName(s.key, it)}" }
    }
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val sms = SmsRepository(app)
    private val store = TagStore(app)

    private val _state = MutableStateFlow(
        UiState(
            categories = store.categories(),
            tags = store.tags(),
            cardNames = store.cardNames(),
            aliases = store.aliases(),
            knownCards = store.knownCards(),
            combined = store.combined(),
        ),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    // Parsing is the slow part, so each message is parsed once.
    private val parsed = HashMap<Long, Transaction?>()
    private var inbox: List<Sms> = emptyList()

    fun load() {
        viewModelScope.launch {
            inbox = sms.inbox()
            rebuild()
        }
    }

    /** Rebuilds entries from the last inbox read, e.g. after cards were merged. */
    private suspend fun rebuild() {
        val aliases = _state.value.aliases
        val (entries, senders) = withContext(Dispatchers.Default) { build(inbox, aliases) }
        _state.update { it.copy(loading = false, entries = entries, senders = senders) }
    }

    private fun build(inbox: List<Sms>, aliases: Map<String, String>): Pair<List<Entry>, List<SenderInfo>> {
        // Raw card per message, before merges.
        val raw = HashMap<Long, String?>()
        val entries = inbox.map { m ->
            val txn = synchronized(parsed) {
                if (parsed.containsKey(m.id)) parsed[m.id]
                else TransactionParser.parse(m.body).also { parsed[m.id] = it }
            }
            val key = SenderKey.of(m.address)
            val acct = txn?.account ?: TransactionParser.accountOf(m.body)
            raw[m.id] = acct
            Entry(m, key, acct?.let { Cards.resolve(aliases, key, it) }, txn)
        }
        val pairs = Transfers.pair(
            entries.mapNotNull { e ->
                e.txn?.let { TransferCandidate(e.sms.id, e.sms.date, it.type, it.amount, it.currency, e.account) }
            },
        )
        val paired = if (pairs.isEmpty()) entries else entries.map { e -> pairs[e.sms.id]?.let { e.copy(transferWith = it) } ?: e }
        return paired to senders(paired, raw, aliases)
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

    private fun refreshTags() {
        _state.update {
            it.copy(
                categories = store.categories(),
                tags = store.tags(),
                cardNames = store.cardNames(),
                aliases = store.aliases(),
                knownCards = store.knownCards(),
                combined = store.combined(),
            )
        }
    }

    /** Adds [categoryId] to, or takes it out of, the combined view on Home. */
    fun toggleCombined(categoryId: String) {
        val now = store.combined()
        store.setCombined(if (categoryId in now) now - categoryId else now + categoryId)
        refreshTags()
    }
}

data class Totals(
    val spent: Map<String, Double>,
    val received: Map<String, Double>,
    val count: Int,
    /** Money moved between two accounts that are both in the list, left out of spent and received. */
    val moved: Map<String, Double> = emptyMap(),
)

/**
 * Spent and received for these entries. A transfer whose two sides are both in the list nets
 * to nothing, so it is left out and reported as [Totals.moved] instead.
 */
fun List<Entry>.totals(): Totals {
    val spent = HashMap<String, Double>()
    val received = HashMap<String, Double>()
    val moved = HashMap<String, Double>()
    val ids = if (any { it.transferWith != null }) mapTo(HashSet<Long>()) { it.sms.id } else emptySet()
    var count = 0
    for (e in this) {
        val t = e.txn ?: continue
        if (e.transferWith != null && e.transferWith in ids) {
            if (t.type == TxnType.DEBIT) moved[t.currency] = (moved[t.currency] ?: 0.0) + t.amount
            continue
        }
        count++
        val bucket = if (t.type == TxnType.DEBIT) spent else received
        bucket[t.currency] = (bucket[t.currency] ?: 0.0) + t.amount
    }
    return Totals(spent, received, count, moved)
}

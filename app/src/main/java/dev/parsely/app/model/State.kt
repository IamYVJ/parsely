package dev.parsely.app.model

import dev.parsely.app.data.AccountInfo
import dev.parsely.app.data.Cards
import dev.parsely.app.data.Category
import dev.parsely.app.data.Correction
import dev.parsely.app.data.Label
import dev.parsely.app.data.SenderEdit
import dev.parsely.app.data.Sms
import dev.parsely.app.data.Tags
import dev.parsely.app.data.isDeleted
import dev.parsely.app.parse.Banks
import dev.parsely.app.parse.Bill
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType

// What the screens show, built from the inbox and the saved tags. Plain Kotlin, so it can be unit tested.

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
    /** A credit card bill, for a statement or payment reminder; see [dev.parsely.app.parse.BillParser]. */
    val bill: Bill? = null,
    /** For a refund, the purchase it gives money back for, when found; see [dev.parsely.app.parse.Refunds]. */
    val refundOf: RefundLink? = null,
    /** For a purchase, how much of it has been refunded. */
    val refunded: Double = 0.0,
    /** For messages about one payment, the message that stands for them all, itself included; see [linkEntries]. */
    val sameAs: Long? = null,
    /** What the user said about this message, or about another one on the same payment. */
    val correction: Correction? = null,
    /** For a corrected message, the transaction as the parser read it. */
    val original: Transaction? = null,
)

/** The purchase a refund was matched to. */
data class RefundLink(
    val id: Long,
    /** Epoch millis. */
    val date: Long,
    /** The purchase's merchant, as its message names it. */
    val merchant: String?,
)

/** The bank that sent this, or the sender itself when it isn't a known bank: one bank uses several sender IDs. */
val Entry.bank: String get() = Banks.ofSender(senderKey) ?: senderKey

/** Whether this is a refund matched to a purchase: it lowers spending instead of adding to what came in. */
val Entry.isMatchedRefund: Boolean get() = refundOf != null && txn?.type == TxnType.CREDIT

/** Who the money went to: for a matched refund, the merchant of its purchase. */
val Entry.spendName: String? get() = refundOf?.merchant ?: txn?.counterparty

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
    /** Category id to its monthly spending limit, in rupees. */
    val budgets: Map<String, Double> = emptyMap(),
    /** Spending labels, such as "Food". */
    val labels: List<Label> = emptyList(),
    /** Merchant key (see [Merchants.key]) to label id. */
    val merchantLabels: Map<String, String> = emptyMap(),
    /** Tag suggestions the user said no to; see [TagSuggestion.dismissKey]. */
    val dismissedSuggestions: Set<String> = emptySet(),
    /** Message key to what the user said about it; see [Correction]. */
    val corrections: Map<String, Correction> = emptyMap(),
    /** Whether transactions stay after their message is deleted. */
    val keepHistory: Boolean = true,
) {
    /** The categories added together on Home: those picked, or all of them when none are. */
    val combinedIds: Set<String>
        get() {
            val all = categories.map { it.id }.toSet()
            return combined.intersect(all).ifEmpty { all }
        }

    /** What to save as picked once [categoryId] is added or taken out; nothing stands for all, new ones too. */
    fun combinedToggling(categoryId: String): Set<String> {
        val now = combinedIds
        val next = if (categoryId in now) now - categoryId else now + categoryId
        return if (next.size == categories.size) emptySet() else next
    }

    /** The messages to save so their transactions outlast them: those in the inbox and in a category. */
    fun messagesToKeep(): List<Sms> =
        entries.filter { !it.sms.isDeleted && (it.original ?: it.txn) != null && categoryOf(it) != null }.map { it.sms }

    /** How many transactions are here only because they were saved. */
    val deletedCount: Int get() = entries.count { it.sms.isDeleted && it.txn != null && categoryOf(it) != null }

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

    /**
     * [corrections] with [e]'s set to [c], or taken away with null. It holds for the payment, so it replaces
     * what was said on any other message about it.
     */
    fun correctionsWith(e: Entry, c: Correction?): Map<String, Correction> {
        val payment = if (e.sameAs == null) listOf(e) else entries.filter { it.sameAs == e.sameAs }
        val rest = corrections - payment.map { it.sms.key }.toSet()
        return if (c == null) rest else rest + (e.sms.key to c)
    }

    fun categoryOf(e: Entry): String? = Tags.categoryOf(tags, e.senderKey, e.account)

    fun entriesFor(categoryId: String): List<Entry> = entriesFor(setOf(categoryId))

    /** Entries in any of [categoryIds]. Each entry is in one category, so none is counted twice. */
    fun entriesFor(categoryIds: Set<String>): List<Entry> =
        entries.filter { categoryOf(it) in categoryIds }.withoutRepeats()

    /** Entries in any category. */
    fun categorised(): List<Entry> = entries.filter { categoryOf(it) != null }.withoutRepeats()

    fun sendersFor(categoryId: String): List<SenderInfo> = sendersFor(setOf(categoryId))

    fun sendersFor(categoryIds: Set<String>): List<SenderInfo> =
        senders.filter { s -> categoryIds.any { Tags.senderIn(tags, s.key, it) } }
}

/**
 * This list with each payment counted once: when several messages here are about one payment
 * ([Entry.sameAs]), all but one lose their transaction and read as plain messages. A message whose
 * twin is in a category not shown here still counts.
 */
fun List<Entry>.withoutRepeats(): List<Entry> {
    if (none { it.sameAs != null }) return this
    val counts = HashMap<Long, Long>()
    for (e in this) {
        val payment = e.sameAs ?: continue
        if (e.sms.id == payment || payment !in counts) counts[payment] = e.sms.id
    }
    return map { if (it.sameAs != null && counts[it.sameAs] != it.sms.id) it.copy(txn = null) else it }
}

/** The ids a transfer's other side can have in this list, or none when it has no transfers. */
internal fun List<Entry>.transferIds(): Set<Long> {
    if (none { it.transferWith != null }) return emptySet()
    return flatMapTo(HashSet()) { listOfNotNull(it.sms.id, it.sameAs) }
}

data class Totals(
    /** Spending, after refunds; never below zero. */
    val spent: Map<String, Double>,
    val received: Map<String, Double>,
    val count: Int,
    /** Money moved between two accounts that are both in the list, left out of spent and received. */
    val moved: Map<String, Double> = emptyMap(),
    /** Refunds matched to a purchase, taken off [spent] instead of added to [received]. */
    val refunded: Map<String, Double> = emptyMap(),
    /**
     * The part of [refunded] beyond what was spent, when the purchase was in an earlier period. [spent]
     * stops at zero, so months add up to their year only once this is taken off.
     */
    val refundedOver: Map<String, Double> = emptyMap(),
)

/**
 * Spent and received for these entries. A transfer whose two sides are both in the list nets
 * to nothing, so it is left out and reported as [Totals.moved] instead. A refund matched to a
 * purchase lowers spending in the month it arrives, whether or not the purchase is in the list.
 */
fun List<Entry>.totals(): Totals {
    val spent = HashMap<String, Double>()
    val received = HashMap<String, Double>()
    val moved = HashMap<String, Double>()
    val refunded = HashMap<String, Double>()
    val ids = transferIds()
    var count = 0
    for (e in this) {
        val t = e.txn ?: continue
        if (e.transferWith != null && e.transferWith in ids) {
            if (t.type == TxnType.DEBIT) moved[t.currency] = (moved[t.currency] ?: 0.0) + t.amount
            continue
        }
        count++
        val bucket = when {
            t.type == TxnType.DEBIT -> spent
            e.isMatchedRefund -> refunded
            else -> received
        }
        bucket[t.currency] = (bucket[t.currency] ?: 0.0) + t.amount
    }
    val over = HashMap<String, Double>()
    for ((currency, amount) in refunded) {
        val net = (spent[currency] ?: 0.0) - amount
        spent[currency] = maxOf(0.0, net)
        if (net <= -0.005) over[currency] = -net
    }
    return Totals(spent, received, count, moved, refunded, over)
}

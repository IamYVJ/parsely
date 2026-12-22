package dev.parsely.app.parse

import kotlin.math.abs

/** What [Transfers.pair] needs to know about a transaction. */
data class TransferCandidate(
    val id: Long,
    /** Epoch millis. */
    val date: Long,
    val type: TxnType,
    val amount: Double,
    val currency: String,
    /** The card or account, after merges. Only a card bill payment is paired without one. */
    val account: String?,
    /** The bank, or the sender when it isn't a known bank's. */
    val bank: String = "",
    /** Whether it clears a card bill; see [Transaction.cardPayment]. */
    val cardPayment: Boolean = false,
    /** The payment's number; see [Transaction.ref]. */
    val ref: String? = null,
    /** Who was paid or who paid, in lowercase words, when the message names a person or shop. */
    val party: String? = null,
)

/**
 * Finds money moved between the user's own cards and accounts, such as a card bill paid from
 * savings: a debit and a credit of the same amount on two different accounts, close in time.
 * A card's "payment received" message often names no card. It pairs with a debit at another bank,
 * or at the same bank when that debit says it pays a card, so a purchase on the card itself never does.
 *
 * Equal amounts alone can be chance: 500 to a shop and 500 from a friend. So two UPI payments with
 * different numbers never pair, and nor do two that name different people; money sent to oneself
 * shows one's own name on both sides.
 * Each transaction is in at most one pair.
 */
object Transfers {
    const val WINDOW_MS = 2L * 24 * 60 * 60 * 1000

    /** Each paired transaction's id to its partner's id, both ways. Closest pairs in time win. */
    fun pair(items: List<TransferCandidate>): Map<Long, Long> {
        // Credits by amount in paise and currency, so each debit only looks at likely matches.
        val credits = items.filter { it.type == TxnType.CREDIT && (it.account != null || it.cardPayment) }
            .groupBy { Math.round(it.amount * 100) to it.currency }
        val options = ArrayList<Triple<Long, TransferCandidate, TransferCandidate>>()
        for (d in items) {
            if (d.type != TxnType.DEBIT || d.account == null) continue
            for (c in credits[Math.round(d.amount * 100) to d.currency].orEmpty()) {
                val gap = abs(c.date - d.date)
                val apart = if (c.account == null) c.bank != d.bank || d.cardPayment else c.account != d.account
                if (apart && gap <= WINDOW_MS && canBeOne(d, c)) options += Triple(gap, d, c)
            }
        }
        val out = HashMap<Long, Long>()
        for ((_, d, c) in options.sortedBy { it.first }) {
            if (d.id in out || c.id in out) continue
            out[d.id] = c.id
            out[c.id] = d.id
        }
        return out
    }

    /** Whether nothing in the messages says that [d] and [c] are two different payments. */
    private fun canBeOne(d: TransferCandidate, c: TransferCandidate): Boolean {
        if (d.cardPayment || c.cardPayment) return true
        if (d.ref != null && c.ref != null) {
            if (d.ref == c.ref) return true
            if (isUpiRef(d.ref) && isUpiRef(c.ref)) return false
        }
        if (d.party == null || c.party == null) return true
        val other = c.party.split(' ').filter { it.length >= 3 }
        return d.party.split(' ').filter { it.length >= 3 }.any { a -> other.any { b -> a == b || (minOf(a.length, b.length) >= 4 && (a.startsWith(b) || b.startsWith(a))) } }
    }

    private fun isUpiRef(ref: String) = ref.length == 12 && ref.all { it.isDigit() }
}

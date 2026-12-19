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
    /** The card or account, after merges. Transactions without one are never paired. */
    val account: String?,
)

/**
 * Finds money moved between the user's own cards and accounts, such as a card bill paid from
 * savings: a debit and a credit of the same amount on two different accounts, close in time.
 * Each transaction is in at most one pair.
 */
object Transfers {
    const val WINDOW_MS = 2L * 24 * 60 * 60 * 1000

    /** Each paired transaction's id to its partner's id, both ways. Closest pairs in time win. */
    fun pair(items: List<TransferCandidate>): Map<Long, Long> {
        // Credits by amount in paise and currency, so each debit only looks at likely matches.
        val credits = items.filter { it.type == TxnType.CREDIT && it.account != null }
            .groupBy { Math.round(it.amount * 100) to it.currency }
        val options = ArrayList<Triple<Long, TransferCandidate, TransferCandidate>>()
        for (d in items) {
            if (d.type != TxnType.DEBIT || d.account == null) continue
            for (c in credits[Math.round(d.amount * 100) to d.currency].orEmpty()) {
                val gap = abs(c.date - d.date)
                if (c.account != d.account && gap <= WINDOW_MS) options += Triple(gap, d, c)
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
}

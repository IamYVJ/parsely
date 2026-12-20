package dev.parsely.app.parse

/** What [Refunds.match] needs to know about a transaction. */
data class RefundCandidate(
    val id: Long,
    /** The sender key; a refund that names no card is matched among this sender's purchases. */
    val sender: String,
    /** Epoch millis. */
    val date: Long,
    val type: TxnType,
    val amount: Double,
    val currency: String,
    /** The card or account, after merges. */
    val account: String?,
    /** A key for the merchant, so spellings of one merchant compare equal; null when none is named. */
    val merchant: String?,
    /** Whether this is a refund credit; see [Transaction.refund]. */
    val refund: Boolean,
)

/**
 * Finds the purchase each refund gives money back for: an earlier debit on the same card (or from
 * the same sender, when the refund names no card), in the same currency, at most [WINDOW_MS] before it.
 *
 * A purchase of the same amount is picked first, the same merchant's before others, then the
 * closest. Failing that, a refund may be part of a larger purchase, but only one with exactly the
 * same merchant key, not a generic one such as "payment"; several such refunds may share one
 * purchase, up to its amount.
 */
object Refunds {
    const val WINDOW_MS = 60L * 24 * 60 * 60 * 1000

    /** Merchant keys too vague to tie a partial refund to a purchase. */
    private val generic = setOf("payment", "transfer", "money transfer", "refund", "upi", "imps", "neft", "rtgs", "online", "merchant")

    /**
     * Each matched refund's id to its purchase's id. [sameMerchant] says whether two merchant keys
     * are one merchant, to prefer that purchase among equal amounts; by default they must be equal.
     */
    fun match(
        items: List<RefundCandidate>,
        sameMerchant: (String, String) -> Boolean = { a, b -> a == b },
    ): Map<Long, Long> {
        val debits = items.filter { it.type == TxnType.DEBIT }.groupBy { it.sender to it.currency }
        val left = HashMap<Long, Long>() // purchase id to paise not yet refunded
        val out = HashMap<Long, Long>()
        val refunds = items.filter { it.refund && it.type == TxnType.CREDIT }.sortedBy { it.date }
        for (r in refunds) {
            val paise = Math.round(r.amount * 100)
            val best = debits[r.sender to r.currency].orEmpty().asSequence()
                .filter { d -> (r.account == null || d.account == r.account) && d.date <= r.date && r.date - d.date <= WINDOW_MS }
                .mapNotNull { d ->
                    val remaining = left[d.id] ?: Math.round(d.amount * 100)
                    val same = r.merchant != null && d.merchant != null && sameMerchant(r.merchant, d.merchant)
                    val rank = when {
                        remaining == paise && same -> 0
                        remaining == paise -> 1
                        paise < remaining && r.merchant != null && r.merchant == d.merchant && r.merchant !in generic -> 2
                        else -> return@mapNotNull null
                    }
                    Triple(d, rank, r.date - d.date)
                }
                .minWithOrNull(compareBy({ it.second }, { it.third }))
                ?.first ?: continue
            left[best.id] = (left[best.id] ?: Math.round(best.amount * 100)) - paise
            out[r.id] = best.id
        }
        return out
    }
}

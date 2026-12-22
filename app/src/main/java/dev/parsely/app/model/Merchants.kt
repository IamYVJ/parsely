package dev.parsely.app.model

import dev.parsely.app.parse.TxnType

/**
 * Merchant names as banks write them vary: "SWIGGY", "Swiggy Ltd", "PAYU*SWIGGY". [Merchants.key]
 * reduces a name to the words that tell merchants apart, so those read as one.
 */
object Merchants {
    // Company suffixes, payment gateways and filler that say nothing about who was paid.
    private val noise = setOf(
        "pvt", "private", "ltd", "limited", "llp", "inc", "corp", "co", "company", "india", "in", "com", "www",
        "the", "and", "of", "upi", "payu", "razorpay", "rzp", "billdesk", "ccavenue", "cashfree", "pg", "ecom", "pos",
    )

    /**
     * The words of [name] that identify the merchant, lowercased; empty if none do. For a UPI ID
     * ("swiggy@icici") only the part before the @ counts, since the bank after it varies.
     */
    fun key(name: String): String =
        name.lowercase().replace(Regex("""@[a-z0-9.]+"""), " ").split(Regex("""[^a-z0-9]+"""))
            .filter { it.isNotEmpty() && it !in noise && !it.all(Char::isDigit) }
            .joinToString(" ")

    /**
     * Whether merchant key [k] belongs under [key]: the same words, the same letters spaced
     * differently ("bigbasket", "big basket"), or more words after them
     * ("swiggy instamart" under "swiggy").
     */
    fun isUnder(k: String, key: String): Boolean =
        k == key || k.startsWith("$key ") || (k.replace(" ", "") == key.replace(" ", ""))

    /** Whether keys [a] and [b] name one merchant, either way round; see [isUnder]. */
    fun same(a: String, b: String): Boolean = isUnder(a, b) || isUnder(b, a)

    /** Maps each key to the one it is grouped under: the shortest key it [isUnder]. */
    fun groups(keys: Collection<String>): Map<String, String> {
        val sorted = keys.filter { it.isNotEmpty() }.distinct().sortedWith(compareBy({ it.length }, { it }))
        val out = HashMap<String, String>()
        sorted.forEachIndexed { i, k ->
            out[k] = (0 until i).firstOrNull { isUnder(k, sorted[it]) }?.let { out[sorted[it]] } ?: k
        }
        return out
    }
}

/** A merchant's debits in a list of entries. */
data class MerchantTotal(
    /** See [Merchants.key]. */
    val key: String,
    /** The name as messages write it most often. */
    val name: String,
    val amount: Double,
    val currency: String,
    val count: Int,
)

/**
 * Money spent per merchant, most first, in one currency; see [mainCurrency]. Transfers between two accounts
 * that are both in the list are left out, as in [totals]; so are debits that name no merchant.
 * Refunds matched to a purchase are taken off its merchant; a merchant refunded in full drops out.
 */
fun List<Entry>.topMerchants(): List<MerchantTotal> {
    val spending = spending { it.spendName?.takeIf { n -> n.isNotBlank() } != null }
    val currency = spending.currency ?: return emptyList()
    val inCurrency = spending.entries.filter { it.txn!!.currency == currency }
    val groups = Merchants.groups(inCurrency.map { Merchants.key(it.spendName!!) })
    return inCurrency.groupBy { groups[Merchants.key(it.spendName!!)] ?: "" }
        .filterKeys { it.isNotEmpty() }
        .mapNotNull { (key, es) ->
            val debits = es.filter { it.txn!!.type == TxnType.DEBIT }
            val amount = es.sumOf { it.signedSpend }
            if (debits.isEmpty() || amount < 0.5) return@mapNotNull null
            MerchantTotal(
                key = key,
                name = debits.groupingBy { it.txn!!.counterparty!!.trim() }.eachCount().maxByOrNull { it.value }!!.key,
                amount = amount,
                currency = currency,
                count = debits.size,
            )
        }
        .sortedByDescending { it.amount }
}

/** A debit's amount, or a matched refund's as a negative; see [spending]. */
internal val Entry.signedSpend: Double get() = if (txn!!.type == TxnType.DEBIT) txn.amount else -txn.amount

/** Debits and matched refunds that pass [keep], and the currency to add them up in; see [mainCurrency]. */
internal class Spending(val entries: List<Entry>, val currency: String?)

/**
 * The debits and matched refunds in this list that pass [keep], leaving out transfers between two
 * accounts that are both in the list, as [totals] does.
 */
internal fun List<Entry>.spending(keep: (Entry) -> Boolean = { true }): Spending {
    val ids = transferIds()
    val list = filter { e ->
        val t = e.txn
        t != null && (t.type == TxnType.DEBIT || e.isMatchedRefund) &&
            !(e.transferWith != null && e.transferWith in ids) && keep(e)
    }
    val currency = mainCurrency(list.groupBy { it.txn!!.currency }.mapValues { (_, es) -> es.sumOf { it.signedSpend } })
    return Spending(list, currency)
}

/**
 * The currency to show when only one fits: rupees when there are any, or else the one spent most.
 * Amounts in different currencies can't be compared, so 3,000 yen don't outweigh 2,000 rupees.
 */
internal fun mainCurrency(spent: Map<String, Double>): String? =
    if ("INR" in spent) "INR" else spent.maxByOrNull { it.value }?.key

/** Whether [e] is a transaction with the merchant grouped under [key] by [topMerchants], or a refund of one. */
fun Entry.isMerchant(key: String): Boolean {
    val name = spendName ?: return false
    return Merchants.isUnder(Merchants.key(name), key)
}

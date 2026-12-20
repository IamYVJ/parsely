package dev.parsely.app.model

import dev.parsely.app.data.Label
import dev.parsely.app.parse.TxnType

/**
 * The label of merchant [key] in [merchantLabels]: its own, or else that of the longest key it is
 * under (see [Merchants.isUnder]), so labelling "swiggy" covers "swiggy instamart" too.
 */
fun labelFor(merchantLabels: Map<String, String>, key: String): String? {
    if (key.isEmpty()) return null
    merchantLabels[key]?.let { return it }
    return merchantLabels.entries.filter { Merchants.isUnder(key, it.key) }.maxByOrNull { it.key.length }?.value
}

/** The merchant key of a transaction, or null when it names none. */
fun Entry.merchantKey(): String? = txn?.counterparty?.let { Merchants.key(it) }?.takeIf { it.isNotEmpty() }

/** The label of [e]'s merchant, if it has one and the label still exists. */
fun UiState.labelOf(e: Entry): Label? {
    val id = e.merchantKey()?.let { labelFor(merchantLabels, it) } ?: return null
    return labels.firstOrNull { it.id == id }
}

/** Spending with one label, or with none when [label] is null. */
data class LabelTotal(
    val label: Label?,
    val amount: Double,
    val currency: String,
    val count: Int,
    /** Where it went, most first. */
    val merchants: List<MerchantTotal>,
)

/**
 * Spending in [entries] per label, most first, with unlabelled spending last. In the currency spent
 * most; transfers between two accounts that are both in [entries] are left out, as in [totals].
 */
fun UiState.spendingByLabel(entries: List<Entry>): List<LabelTotal> {
    val ids = if (entries.any { it.transferWith != null }) entries.mapTo(HashSet<Long>()) { it.sms.id } else emptySet()
    val debits = entries.filter { e ->
        e.txn?.type == TxnType.DEBIT && !(e.transferWith != null && e.transferWith in ids)
    }
    val currency = debits.groupBy { it.txn!!.currency }.maxByOrNull { (_, es) -> es.sumOf { it.txn!!.amount } }?.key
        ?: return emptyList()
    val byLabel = debits.filter { it.txn!!.currency == currency }.groupBy { labelOf(it) }
    val totals = byLabel.map { (label, es) ->
        LabelTotal(label, es.sumOf { it.txn!!.amount }, currency, es.size, es.topMerchants())
    }
    return totals.filter { it.label != null }.sortedByDescending { it.amount } + totals.filter { it.label == null }
}

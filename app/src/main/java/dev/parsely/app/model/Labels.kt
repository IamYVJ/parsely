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

/** The merchant key of a transaction (for a matched refund, of its purchase), or null when it names none. */
fun Entry.merchantKey(): String? = spendName?.let { Merchants.key(it) }?.takeIf { it.isNotEmpty() }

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
 * Spending in [entries] per label, most first, with unlabelled spending last. In one currency,
 * see [mainCurrency]; transfers between two accounts that are both in [entries] are left out, as in [totals], and
 * refunds matched to a purchase are taken off its merchant's label.
 */
fun UiState.spendingByLabel(entries: List<Entry>): List<LabelTotal> {
    val spending = entries.spending()
    val currency = spending.currency ?: return emptyList()
    val byLabel = spending.entries.filter { it.txn!!.currency == currency }.groupBy { labelOf(it) }
    val totals = byLabel.mapNotNull { (label, es) ->
        val count = es.count { it.txn!!.type == TxnType.DEBIT }
        val amount = es.sumOf { it.signedSpend }
        if (count == 0 && amount <= 0.0) null
        else LabelTotal(label, maxOf(0.0, amount), currency, count, es.topMerchants())
    }
    return totals.filter { it.label != null }.sortedByDescending { it.amount } + totals.filter { it.label == null }
}

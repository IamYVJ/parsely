package dev.parsely.app.model

import kotlin.math.floor

/**
 * A search over transactions. Every word in the query must match. A word that reads as an amount
 * ("1299", "₹1,299", "1299.50") matches a transaction of that amount: to the rupee when it has no
 * decimals, exactly when it has. Any word also matches text: the merchant, sender, card, category,
 * label or the message itself.
 */
class SearchQuery(raw: String) {
    private val words: List<Word> = split(raw).map { Word(it.lowercase(), amountOf(it)) }

    val isEmpty: Boolean get() = words.isEmpty()

    /** Whether a transaction of [amount], described by [text] (any case), matches every word. */
    fun matches(amount: Double, text: List<String>): Boolean {
        if (words.isEmpty()) return false
        val hay = text.joinToString("\n").lowercase()
        return words.all { w -> w.amount?.matches(amount) == true || hay.contains(w.text) }
    }

    private data class Word(val text: String, val amount: AmountWord?)

    private data class AmountWord(val value: Double, val exact: Boolean) {
        fun matches(amount: Double): Boolean =
            if (exact) Math.round(amount * 100) == Math.round(value * 100) else floor(amount) == value
    }

    private companion object {
        // "₹ 1,299" and "Rs. 1299" are one word.
        val currencyRx = Regex("""(?i)(?:₹|rs\.?|inr)\s*(?=[0-9])""")
        val amountRx = Regex("""^[0-9][0-9,]*(\.[0-9]{1,2})?$""")

        fun split(raw: String): List<String> =
            raw.replace(currencyRx, "₹").split(Regex("""\s+""")).filter { it.isNotBlank() }

        fun amountOf(word: String): AmountWord? {
            val w = word.removePrefix("₹").let { if (it.endsWith(".")) it.dropLast(1) else it }
            if (!amountRx.matches(w)) return null
            val v = w.replace(",", "").toDoubleOrNull() ?: return null
            return AmountWord(v, exact = w.contains('.'))
        }
    }
}

/** Transactions in the user's categories that match [query], newest first. */
fun UiState.search(query: String): List<Entry> {
    val q = SearchQuery(query)
    if (q.isEmpty) return emptyList()
    val names = categories.associate { it.id to it.name }
    return categorised().filter { e ->
        val t = e.txn ?: return@filter false
        val category = categoryOf(e) ?: return@filter false
        q.matches(
            t.amount,
            listOfNotNull(
                t.counterparty,
                e.refundOf?.merchant,
                e.senderKey,
                e.account,
                e.account?.let { cardName(e.senderKey, it) },
                names[category],
                labelOf(e)?.name,
                e.sms.body,
            ),
        )
    }
}

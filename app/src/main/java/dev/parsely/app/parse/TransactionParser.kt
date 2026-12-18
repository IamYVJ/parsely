package dev.parsely.app.parse

enum class TxnType { DEBIT, CREDIT }

data class Transaction(
    val type: TxnType,
    val amount: Double,
    val currency: String,
    /** Merchant, place, payee or payer, when the message names one. */
    val counterparty: String?,
    /** Masked account or card, e.g. "XX1234". */
    val account: String?,
    /** Available balance or limit after the transaction, when given. */
    val balance: Double?,
)

/**
 * Pulls credit/debit transactions out of bank and card SMS.
 *
 * It is rule based and works fully offline. Messages that are not transactions
 * (OTPs, offers, statements, reminders) return null.
 */
object TransactionParser {

    private const val CUR = """(?:INR|Rs\.?|₹|USD|US\$|\$|EUR|€|GBP|£|AED|SGD)"""
    private const val NUM = """([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""

    private val amountRx = Regex("""(?i)($CUR)\s*$NUM""")
    private val amountAfterRx = Regex("""(?i)(?<![A-Za-z])$NUM\s*(INR|Rs\.?)(?![A-Za-z])""")

    private val balanceLead = Regex(
        """(?i)(?:bal(?:ance)?|avl\.?|avbl\.?|available|lmt|limit|outstanding|due)\W{0,3}(?:[A-Za-z.]+\W{0,3}){0,3}$""",
    )

    private val ignoreRx = Regex(
        """(?i)\b(otp|one[- ]time password|verification code|passcode|""" +
            """will be (?:debited|credited|charged|deducted)|""" +
            """(?:minimum|total) (?:amount )?due|is due|due (?:date|on|by)|statement (?:is|has been) generated|""" +
            """pre-?approved|apply now|congratulations|loan of upto|""" +
            """request(?:ed)? (?:money|payment)|has requested|collect request|""" +
            """declined|failed|unsuccessful|not been processed)\b""",
    )

    private val debitWords = listOf(
        "debited", "debit of", "spent", "withdrawn", "withdrawal", "purchase", "paid", "sent",
        "used for", "used at", "charged", "deducted", "txn of", "transaction of", "dr.", "dr ",
        "payment of", "transferred", "thank you for using", "used on",
    )
    private val creditWords = listOf(
        "credited", "credit of", "received", "deposited", "refund", "reversed", "reversal",
        "cashback", "cr.", "cr ",
    )

    // Words that end a merchant/payee name.
    private const val STOP =
        """(?=\s+(?:on|dated|ref|refno|reference|txn|using|via|avl|avbl|bal|upi|imps|neft|rtgs|for|by|with|is|has|was|thru|through|from|to|at|if|not|call|info|in|card|a/c)\b|[.,;:(]\s|[.,;:]?$|\s*\(|\s+\d{1,2}[-/ ])"""
    private const val NAME = """([A-Za-z0-9][A-Za-z0-9&'@._*\-/ ]{1,60}?)"""

    private val atRx = Regex("""(?i)\bat\s+$NAME$STOP""")
    private val toRx = Regex("""(?i)\b(?:to|towards|for)\s+(?:vpa\s+|merchant\s+)?$NAME$STOP""")
    private val fromRx = Regex("""(?i)\b(?:from|by)\s+(?:vpa\s+)?$NAME$STOP""")
    private val infoRx = Regex("""(?i)\binfo[:\s]+$NAME$STOP""")
    private val semiNameRx = Regex("""(?i);\s*$NAME\s+credited""")

    private val notAName = Regex(
        """(?i)^(your|you|the|a/?c|ac|acct|account|card|credit card|debit card|bank|beneficiary|""" +
            """[x*]+\d+|\d+|upi|imps|neft|rtgs|pos|internet banking|net ?banking|mobile ?banking|""" +
            """rs\.?|inr|₹|amount|avl|available|txn|transaction|ref|date|on|time)\b""",
    )

    private val accountRx = Regex(
        """(?i)(?:a/c|acct|account|ac|card)(?:\s*(?:no\.?|number|ending(?:\s+with|\s+in)?))?\W{0,4}([x*.]{1,12}\s?)?(\d{3,6})\b""",
    )
    private val endingRx = Regex("""(?i)ending(?:\s+with|\s+in)?\s+(\d{3,6})""")

    fun parse(body: String): Transaction? {
        val text = body.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        if (ignoreRx.containsMatchIn(text)) return null

        val lower = text.lowercase()
        val debitAt = firstIndex(lower, debitWords)
        val creditAt = firstIndex(lower, creditWords)
        if (debitAt < 0 && creditAt < 0) return null

        val type = when {
            creditAt < 0 -> TxnType.DEBIT
            debitAt < 0 -> TxnType.CREDIT
            // "payment of Rs X received" on a card is money coming in
            lower.contains("payment") && lower.contains("received") -> TxnType.CREDIT
            debitAt <= creditAt -> TxnType.DEBIT
            else -> TxnType.CREDIT
        }

        val amounts = findAmounts(text)
        val txnAmount = amounts.firstOrNull { !it.isBalance } ?: return null
        if (txnAmount.value <= 0.0) return null
        val balance = amounts.firstOrNull { it.isBalance && it.start > txnAmount.start }?.value

        return Transaction(
            type = type,
            amount = txnAmount.value,
            currency = txnAmount.currency,
            counterparty = counterparty(text, type),
            account = account(text),
            balance = balance,
        )
    }

    private data class Amount(val value: Double, val currency: String, val start: Int, val isBalance: Boolean)

    private fun findAmounts(text: String): List<Amount> {
        val found = mutableListOf<Amount>()
        for (m in amountRx.findAll(text)) {
            val v = m.groupValues[2].replace(",", "").toDoubleOrNull() ?: continue
            found += Amount(v, normalizeCurrency(m.groupValues[1]), m.range.first, isBalance(text, m.range.first))
        }
        for (m in amountAfterRx.findAll(text)) {
            if (found.any { m.range.first <= it.start && it.start <= m.range.last }) continue
            if (found.any { it.start <= m.range.first && m.range.first <= it.start + 20 }) continue
            val v = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: continue
            found += Amount(v, normalizeCurrency(m.groupValues[2]), m.range.first, isBalance(text, m.range.first))
        }
        return found.sortedBy { it.start }
    }

    private fun isBalance(text: String, start: Int): Boolean {
        val before = text.substring(maxOf(0, start - 30), start)
        return balanceLead.containsMatchIn(before)
    }

    private fun normalizeCurrency(raw: String): String = when (raw.uppercase().trimEnd('.')) {
        "INR", "RS", "₹" -> "INR"
        "USD", "US$", "$" -> "USD"
        "EUR", "€" -> "EUR"
        "GBP", "£" -> "GBP"
        else -> raw.uppercase()
    }

    private fun counterparty(text: String, type: TxnType): String? {
        val order = when (type) {
            TxnType.DEBIT -> listOf(atRx, semiNameRx, toRx, infoRx)
            TxnType.CREDIT -> listOf(fromRx, infoRx, atRx, semiNameRx)
        }
        for (rx in order) {
            for (m in rx.findAll(text)) {
                val name = clean(m.groupValues[1]) ?: continue
                return name
            }
        }
        return null
    }

    private fun clean(raw: String): String? {
        val s = raw.trim().trim('.', ',', '-', '*', ' ')
        if (s.length < 2) return null
        if (notAName.containsMatchIn(s)) return null
        if (s.all { it.isDigit() || it == ' ' || it == '/' || it == '-' }) return null
        return s.take(40)
    }

    private fun account(text: String): String? {
        accountRx.find(text)?.let { return "XX" + it.groupValues[2].takeLast(4) }
        endingRx.find(text)?.let { return "XX" + it.groupValues[1].takeLast(4) }
        return null
    }

    private fun firstIndex(lower: String, words: List<String>): Int {
        var best = -1
        for (w in words) {
            val i = Regex("""(?<![a-z])${Regex.escape(w)}""").find(lower)?.range?.first ?: continue
            if (best < 0 || i < best) best = i
        }
        return best
    }
}

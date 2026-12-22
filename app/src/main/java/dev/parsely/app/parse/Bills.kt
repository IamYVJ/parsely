package dev.parsely.app.parse

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A credit card bill, from a statement or a payment reminder. */
data class Bill(
    /** Masked card, e.g. "XX1234", when the message names one. */
    val account: String?,
    val totalDue: Double,
    val minimumDue: Double?,
    val currency: String,
    val dueDate: LocalDate?,
)

/**
 * Reads credit card bills: "statement generated, total due, minimum due, due date" messages and
 * payment reminders. [TransactionParser] skips these on purpose, since they move no money.
 */
object BillParser {
    private const val CUR = """(?:INR|Rs\.?|₹|USD|US\$|\$|EUR|€|GBP|£|AED|SGD)"""
    private const val NUM = """([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    private val amountRx = Regex("""(?i)($CUR)${TransactionParser.GAP}$NUM""")

    private val billRx = Regex("""(?i)\b(?:statement|bill|due|payable|outstanding)\b""")
    private val cardRx = Regex("""(?i)card""")

    // Payment confirmations, offers and OTPs mention dues too, but aren't bills.
    private val notBillRx = Regex(
        """(?i)\b(?:otp|one[- ]time password|verification code|received|thank you for (?:your |the )?payment|""" +
            """has been paid|successfully paid|payment (?:is )?successful|emi (?:offer|conversion)|convert(?:ed)? (?:it |this )?(?:in)?to emi|""" +
            """pre-?approved|apply now|loan of upto)\b""",
    )

    // What comes right before an amount, to tell the minimum from the total and from the card's limit.
    private val minLead = Regex("""(?i)\bmin(?:imum)?\.?\s*(?:amt\.?|amount)?\s*(?:due|payable)?\W{0,4}$""")
    private val limitLead = Regex("""(?i)\b(?:limit|avl\.?|avbl\.?|available|balance)\b(?:[^.;]{0,30}\b(?:increased|enhanced|raised|upgraded)\b)?[^.;]{0,12}$""")
    private val totalLead = Regex(
        """(?i)\b(?:total|outstanding|amount due|amt\.? due|bill(?:\s+amount)?(?:\s+of)?|statement (?:balance|amount)|payment of|due of|dues of)\b[^.;0-9]{0,24}$""",
    )

    // A due date follows one of these.
    private const val DUE_WINDOW = 40
    // A full stop followed by a space; not the dot in "Rs.500", "Rs. 500", "Min. due" or "05.01.2027".
    private val sentenceEnd = Regex("""(?i)(?<!\b(?:rs|amt|min|no|avl|avbl|dt))[.;!]\s""")

    private val dueLead = Regex("""(?i)\b(?:due\s*(?:date|on|by)?|payable\s+(?:by|on|before)|pay(?:ment)?\s+by|on or before|before)\b""")

    fun parse(body: String, senderKey: String? = null, receivedMillis: Long = System.currentTimeMillis()): Bill? {
        val text = body.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        if (!billRx.containsMatchIn(text) || !cardRx.containsMatchIn(text)) return null
        if (notBillRx.containsMatchIn(text)) return null

        var total: Pair<Double, String>? = null
        var other: Pair<Double, String>? = null
        var minimum: Double? = null
        for (m in amountRx.findAll(text)) {
            val v = m.groupValues[2].replace(",", "").toDoubleOrNull() ?: continue
            val cur = currency(m.groupValues[1])
            val before = text.substring(maxOf(0, m.range.first - 40), m.range.first)
            when {
                minLead.containsMatchIn(before) -> if (minimum == null) minimum = v
                limitLead.containsMatchIn(before) -> {}
                totalLead.containsMatchIn(before) -> if (total == null) total = v to cur
                else -> if (other == null) other = v to cur
            }
        }
        val (amount, currency) = total ?: other ?: return null
        // A bill with nothing to pay is not worth showing.
        if (amount <= 0.0) return null

        val received = Instant.ofEpochMilli(receivedMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        return Bill(
            account = TransactionParser.accountOf(text, senderKey),
            totalDue = amount,
            minimumDue = minimum?.takeIf { it <= amount },
            currency = currency,
            dueDate = dueDate(text, received),
        )
    }

    private fun currency(raw: String): String = when (raw.uppercase().trimEnd('.')) {
        "INR", "RS", "₹" -> "INR"
        "USD", "US$", "$" -> "USD"
        "EUR", "€" -> "EUR"
        "GBP", "£" -> "GBP"
        else -> raw.uppercase()
    }

    /**
     * The first date soon after a "due" word: "Due date: 05-01-2027", or past the amount in
     * "due: Rs 500 by 5 Jan". It stops at the end of the sentence.
     */
    private fun dueDate(text: String, received: LocalDate): LocalDate? {
        for (lead in dueLead.findAll(text)) {
            val after = text.substring(lead.range.last + 1).take(DUE_WINDOW).split(sentenceEnd, limit = 2)[0]
            val d = BillDates.first(after, received) ?: continue
            return d
        }
        return null
    }
}

/** Dates as banks write them in SMS. Day comes before month in numeric dates. */
internal object BillDates {
    private val months = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
    )
    private const val MON = """(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\.?"""

    private val isoRx = Regex("""(?<!\d)(\d{4})-(\d{1,2})-(\d{1,2})(?!\d)""")
    private val numericRx = Regex("""(?<![\d.,])(\d{1,2})[-/.](\d{1,2})[-/.](\d{4}|\d{2})(?!\d|[.,]\d)""")
    private val dayMonthRx = Regex("""(?i)(?<![\d.,])(\d{1,2})(?:st|nd|rd|th)?[-/ ]?$MON(?![a-z])(?:[-/ ,]*(\d{4}|\d{2})(?![\d:]))?""")
    private val monthDayRx = Regex("""(?i)(?<![a-z])$MON\s+(\d{1,2})(?:st|nd|rd|th)?(?![\d,.]\d)(?:,?\s+(\d{4}))?""")

    /**
     * The first date in [text]. A date without a year is the next one on or after [received],
     * less a little: a reminder can arrive a day or two after the due date.
     */
    fun first(text: String, received: LocalDate): LocalDate? {
        val found = listOfNotNull(
            isoRx.find(text)?.let { m -> m.range.first to { of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) } },
            numericRx.find(text)?.let { m -> m.range.first to { of(year(m.groupValues[3]), m.groupValues[2].toInt(), m.groupValues[1].toInt()) } },
            dayMonthRx.find(text)?.let { m ->
                m.range.first to {
                    val month = months.getValue(m.groupValues[2].lowercase().take(3))
                    val day = m.groupValues[1].toInt()
                    m.groupValues[3].takeIf { it.isNotEmpty() }?.let { of(year(it), month, day) } ?: withoutYear(month, day, received)
                }
            },
            monthDayRx.find(text)?.let { m ->
                m.range.first to {
                    val month = months.getValue(m.groupValues[1].lowercase().take(3))
                    val day = m.groupValues[2].toInt()
                    m.groupValues[3].takeIf { it.isNotEmpty() }?.let { of(it.toInt(), month, day) } ?: withoutYear(month, day, received)
                }
            },
        )
        return found.minByOrNull { it.first }?.second?.invoke()
    }

    private fun year(s: String): Int = if (s.length == 2) 2000 + s.toInt() else s.toInt()

    private fun of(y: Int, m: Int, d: Int): LocalDate? = runCatching { LocalDate.of(y, m, d) }.getOrNull()

    private fun withoutYear(month: Int, day: Int, received: LocalDate): LocalDate? {
        val d = of(received.year, month, day) ?: return null
        return if (d < received.minusDays(SLACK_DAYS)) of(received.year + 1, month, day) else d
    }

    private const val SLACK_DAYS = 15L
}

package dev.parsely.app.model

import dev.parsely.app.parse.TxnType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Builds a CSV file of transactions, for spreadsheets. */
object Csv {
    val HEADER = listOf("Date", "Time", "Type", "Amount", "Currency", "Merchant", "Card", "Sender", "Category", "Label", "Note")

    internal val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)
    internal val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    /**
     * One cell. Quoted when it holds a comma, quote or line break. A cell a spreadsheet would run as a
     * formula (starting with = + - @, a tab or a carriage return) gets a leading apostrophe, since
     * merchant names come from messages anyone can send.
     */
    fun cell(value: String): String {
        val safe = if (value.isNotEmpty() && value[0] in "=+-@\t\r") "'$value" else value
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun row(cells: List<String>): String = cells.joinToString(",") { cell(it) }

    /** Amounts are written plainly, with a dot and up to two decimals, so every spreadsheet reads them. */
    fun amount(value: Double): String =
        if (value == Math.floor(value)) value.toLong().toString() else String.format(Locale.ROOT, "%.2f", value)
}

/**
 * The transactions in [entries] as CSV, oldest first, with a header row. Lines end with CRLF, as
 * RFC 4180 asks. Messages that are not transactions are left out.
 */
fun UiState.toCsv(entries: List<Entry>, zone: ZoneId = ZoneId.systemDefault()): String {
    val names = categories.associate { it.id to it.name }
    val sb = StringBuilder()
    sb.append(Csv.row(Csv.HEADER)).append("\r\n")
    for (e in entries.filter { it.txn != null }.sortedBy { it.sms.date }) {
        val t = e.txn!!
        val at = Instant.ofEpochMilli(e.sms.date).atZone(zone)
        val note = when {
            e.transferWith != null -> "Between your accounts"
            e.refundOf != null -> "Refund"
            t.refund -> "Refund"
            e.refunded > 0.0 -> if (e.refunded >= t.amount - 0.5) "Refunded" else "${Csv.amount(e.refunded)} refunded"
            else -> ""
        }
        sb.append(
            Csv.row(
                listOf(
                    at.format(Csv.dateFmt),
                    at.format(Csv.timeFmt),
                    if (t.type == TxnType.DEBIT) "Debit" else "Credit",
                    Csv.amount(t.amount),
                    t.currency,
                    e.spendName ?: "",
                    e.account?.let { cardName(e.senderKey, it) } ?: "",
                    e.senderKey,
                    categoryOf(e)?.let { names[it] } ?: "",
                    labelOf(e)?.name ?: "",
                    note,
                ),
            ),
        ).append("\r\n")
    }
    return sb.toString()
}

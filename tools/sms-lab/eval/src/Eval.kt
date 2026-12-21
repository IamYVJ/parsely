package dev.parsely.eval

import dev.parsely.app.data.Sms
import dev.parsely.app.model.Entry
import dev.parsely.app.model.Merchants
import dev.parsely.app.model.SuggestSender
import dev.parsely.app.model.Suggestions
import dev.parsely.app.model.localDate
import dev.parsely.app.model.subscriptions
import dev.parsely.app.parse.Banks
import dev.parsely.app.parse.BillParser
import dev.parsely.app.parse.RefundCandidate
import dev.parsely.app.parse.Refunds
import dev.parsely.app.parse.SenderKey
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TransactionParser
import dev.parsely.app.parse.TxnType
import java.io.File

/**
 * Runs the app's real parser over the exported SMS and writes a masked report.
 *
 * The parser sees the original text, so results match the app. Everything written
 * to the report is masked (see [Mask]). The console only shows counts.
 *
 * Usage: gradlew -p tools/sms-lab/eval run --args="<private folder>"
 */

private const val RAW_NAME = "sms-raw.tsv"
private const val REPORT_NAME = "sms-report.md"
private const val MAX_PER_SECTION = 150

private val phoneRx = Regex("""^\+?[0-9][0-9 ()\-]{5,}$""")
private val moneyRx = Regex(
    """(?i)(?:INR|Rs\.?|₹|USD|US\$|\$|EUR|€|GBP|£|AED|SGD)\s*[0-9]|[0-9]\s*(?:INR|Rs\.?)(?![A-Za-z])""",
)
private val numberRx = Regex("""[0-9][0-9,]*(?:\.[0-9]{1,2})?""")

private enum class Outcome(val title: String, val about: String) {
    MISSED(
        "Missed: mentions money but no transaction found",
        "Some of these are real transactions the parser skipped. Others are offers, reminders or OTPs that are right to skip.",
    ),
    GAPS(
        "Detected, but a field is missing",
        "Detected as a transaction, but no counterparty (place/payee) or no account was found.",
    ),
    OK(
        "Detected with all main fields",
        "Check that debit/credit and the amount position look right.",
    ),
    ERROR("Parser crashed", "The parser threw an exception on these."),
}

private class Group(val outcome: Outcome, val sender: String, val example: String) {
    var count = 0
    val types = sortedMapOf<String, Int>()
    val notes = sortedMapOf<String, Int>()
    var counterpartyExample: String? = null

    fun note(s: String) { notes[s] = (notes[s] ?: 0) + 1 }
}

fun main(args: Array<String>) {
    val dir = File(args.firstOrNull() ?: (System.getProperty("user.home") + "/parsely-private"))
    val input = File(dir, RAW_NAME)
    if (!input.isFile) {
        System.err.println("error: $input not found. Run export_sms.py first.")
        kotlin.system.exitProcess(1)
    }

    val groups = LinkedHashMap<String, Group>()
    val counts = sortedMapOf<String, Int>()
    fun count(k: String) { counts[k] = (counts[k] ?: 0) + 1 }
    val candidates = ArrayList<RefundCandidate>()
    val entries = ArrayList<Entry>()

    input.forEachLine(Charsets.UTF_8) { line ->
        val cols = line.split('\t', limit = 3)
        if (cols.size < 3) { count("unreadable lines"); return@forEachLine }
        val address = unescape(cols[0])
        val body = unescape(cols[2])
        if (phoneRx.matches(address.trim())) { count("skipped (phone sender)"); return@forEachLine }
        count("messages")

        val sender = SenderKey.of(address)
        var error: String? = null
        val txn: Transaction? = try {
            TransactionParser.parse(body, sender)
        } catch (e: Exception) {
            error = e.javaClass.simpleName // never the message: it can quote the SMS
            null
        }

        if (txn == null && error == null) countBill(body, sender, ::count)
        if (txn != null) {
            val date = cols[1].trim().toLongOrNull() ?: 0L
            // No message text is kept: only what the parser read.
            entries += Entry(Sms(entries.size.toLong(), address, "", date), sender, txn.account?.let { "$sender|$it" }, txn)
            candidates += RefundCandidate(
                candidates.size.toLong(), sender, cols[1].trim().toLongOrNull() ?: 0L, txn.type, txn.amount, txn.currency,
                txn.account?.let { "$sender|$it" }, txn.counterparty?.let { Merchants.key(it) }?.ifEmpty { null }, txn.refund,
            )
        }

        val outcome = when {
            error != null -> Outcome.ERROR
            txn == null && moneyRx.containsMatchIn(body) -> Outcome.MISSED
            txn == null -> { count("no money mentioned (not shown)"); return@forEachLine }
            txn.counterparty == null || txn.account == null -> Outcome.GAPS
            else -> Outcome.OK
        }
        count(outcome.name.lowercase())

        val masked = Mask.text(body.replace(Regex("""\s+"""), " ").trim(), listOfNotNull(txn?.counterparty))
        val key = "${outcome.name}|$sender|${Mask.template(masked)}"
        val g = groups.getOrPut(key) { Group(outcome, sender, masked) }
        g.count++
        if (error != null) g.note("exception: $error")
        if (txn != null) {
            g.types[txn.type.name] = (g.types[txn.type.name] ?: 0) + 1
            g.note("amount: " + position(body, txn.amount))
            g.note("balance: " + (txn.balance?.let { position(body, it) } ?: "none"))
            g.note("account: " + if (txn.account != null) "found" else "none")
            if (txn.counterparty == null) g.note("counterparty: none")
            else if (g.counterpartyExample == null) g.counterpartyExample = Mask.all(txn.counterparty!!)
        }
    }

    countRefunds(candidates, ::count)
    countSubscriptions(entries, ::count)
    countSuggestions(entries, ::count)

    val report = File(dir, REPORT_NAME)
    report.writeText(render(counts, groups.values), Charsets.UTF_8)

    counts.forEach { (k, v) -> println("$k: $v") }
    println("report: $report")
}

/** Counts subscriptions found, as of the newest message. Counts only: never names or amounts. */
private fun countSubscriptions(entries: List<Entry>, count: (String) -> Unit) {
    val today = entries.maxOfOrNull { localDate(it.sms.date) } ?: return
    for (s in entries.subscriptions(today)) {
        count("subscriptions: found")
        count(if (s.mayHaveStopped(today)) "subscriptions: may have stopped" else "subscriptions: active")
        count("subscriptions: " + when (s.charges.size) { in 3..5 -> "3-5"; in 6..11 -> "6-11"; else -> "12+" } + " charges")
    }
}

/** Counts senders a tag would be suggested for on a phone with nothing tagged yet. Counts only: never names. */
private fun countSuggestions(entries: List<Entry>, count: (String) -> Unit) {
    val senders = entries.filter { it.txn != null }.groupBy { it.senderKey }.map { (key, es) ->
        SuggestSender(key, es.size, es.mapNotNull { it.account }.distinct())
    }
    for (s in senders) {
        count(
            when {
                Banks.ofSender(s.key) == null -> "suggestions: sender with transactions, not a bank"
                s.accounts.isEmpty() -> "suggestions: bank sender with transactions, no card named"
                else -> "suggestions: bank sender with transactions and a card"
            },
        )
    }
    val got = Suggestions.suggest(senders, emptyMap(), emptyList())
    got.forEach { count("suggestions: suggested") }
    got.groupBy { Banks.ofSender(it.senderKey) }.forEach { (b, l) -> count("suggestions: per bank $b, ${l.size}") }
    count("suggestions: new categories, " + got.mapNotNull { it.newName }.distinct().size.toString())
}

/** Counts refunds read and matched to a purchase. Counts only: never text or amounts. */
private fun countRefunds(items: List<RefundCandidate>, count: (String) -> Unit) {
    val matches = Refunds.match(items, Merchants::same)
    val byId = items.associateBy { it.id }
    val withDebits = items.filter { it.type == TxnType.DEBIT }.mapTo(HashSet()) { it.sender }
    for (r in items) {
        if (!r.refund) continue
        count("refunds: read")
        if (r.sender in withDebits) count("refunds: from a sender with purchases")
        val d = matches[r.id]?.let { byId[it] } ?: continue
        count("refunds: matched to a purchase")
        if (Math.round(r.amount * 100) != Math.round(d.amount * 100)) count("refunds: matched, part of a purchase")
    }
}

/** Which number in the message the parser picked, e.g. "number 1 of 4". */
private val dueWordsRx = Regex("(?i)\\b(?:statement|due|payable)\\b")

/** Counts card bills read, and messages that look like one but weren't. Counts only: never text. */
private fun countBill(body: String, sender: String, count: (String) -> Unit) {
    val bill = try {
        BillParser.parse(body, sender)
    } catch (e: Exception) {
        count("bills: parser crashed"); return
    }
    if (bill == null) {
        if (body.contains("card", ignoreCase = true) && dueWordsRx.containsMatchIn(body) && moneyRx.containsMatchIn(body)) {
            count("bills: card dues with money mentioned, not read as a bill")
        }
        return
    }
    count("bills: read")
    if (bill.dueDate != null) count("bills: with due date")
    if (bill.minimumDue != null) count("bills: with minimum due")
    if (bill.account != null) count("bills: with card number")
}

private fun position(body: String, value: Double): String {
    val nums = numberRx.findAll(body).mapNotNull { it.value.replace(",", "").toDoubleOrNull() }.toList()
    val i = nums.indexOfFirst { kotlin.math.abs(it - value) < 0.001 }
    return if (i < 0) "not matched" else "number ${i + 1} of ${nums.size}"
}

private fun render(counts: Map<String, Int>, groups: Collection<Group>): String = buildString {
    appendLine("# Parsely parser report (masked)")
    appendLine()
    appendLine("Digits are replaced with 9 and words outside a banking allowlist with X's.")
    appendLine("Messages that differ only in masked values are grouped.")
    appendLine()
    counts.forEach { (k, v) -> appendLine("- $k: $v") }

    for (outcome in Outcome.entries) {
        val list = groups.filter { it.outcome == outcome }.sortedByDescending { it.count }
        if (list.isEmpty()) continue
        appendLine()
        appendLine("## ${outcome.title} (${list.sumOf { it.count }} messages, ${list.size} patterns)")
        appendLine()
        appendLine(outcome.about)
        for (g in list.take(MAX_PER_SECTION)) {
            appendLine()
            val types = if (g.types.isEmpty()) "" else " · " + g.types.entries.joinToString(", ") { "${it.key} ${it.value}" }
            // Non-bank sender IDs (clinics, apps, shops) are masked too; bank IDs are on the allowlist.
            appendLine("### ${g.count}× ${Mask.text(g.sender)}$types")
            appendLine("```text")
            appendLine(g.example.replace("```", "'''"))
            appendLine("```")
            g.counterpartyExample?.let { appendLine("- counterparty (masked): `${it.replace("`", "'")}`") }
            g.notes.forEach { (n, c) -> appendLine("- $n ($c)") }
        }
        if (list.size > MAX_PER_SECTION) {
            appendLine()
            appendLine("_${list.size - MAX_PER_SECTION} more patterns not shown._")
        }
    }
}

private fun unescape(s: String): String {
    val out = StringBuilder(s.length)
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '\\' && i + 1 < s.length) {
            when (s[i + 1]) {
                'n' -> out.append('\n')
                't' -> out.append('\t')
                'r' -> out.append('\r')
                '\\' -> out.append('\\')
                else -> { out.append(c); out.append(s[i + 1]) }
            }
            i += 2
        } else {
            out.append(c); i++
        }
    }
    return out.toString()
}

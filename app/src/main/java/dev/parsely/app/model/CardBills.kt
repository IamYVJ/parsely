package dev.parsely.app.model

import dev.parsely.app.parse.Bill
import dev.parsely.app.parse.TxnType
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max

/** A card's latest bill and what has been paid towards it since. */
data class CardBill(
    /** Sender and card, as [cardKey], of the latest message about the bill. */
    val cardKey: String,
    val bill: Bill,
    /** When the statement, or the first reminder for this bill, arrived. Payments count from here. */
    val since: Long,
    /** Credits on the card since then, in the bill's currency. */
    val paid: Double,
) {
    val left: Double get() = max(0.0, bill.totalDue - paid)

    /** Paid in full; a rupee short still counts, for rounding. */
    val isPaid: Boolean get() = paid >= bill.totalDue - 1.0

    /** Days until the due date: 0 on the day, negative once it has passed. Null without a due date. */
    fun daysLeft(today: LocalDate): Long? = bill.dueDate?.let { ChronoUnit.DAYS.between(today, it) }
}

/**
 * How far apart two messages about the same bill can be: from the statement to the last reminder when both
 * give the due date, and less than a month when one doesn't, since next month's bill can be for the same total.
 */
private const val SAME_BILL_DAYS = 40L
private const val SAME_BILL_DAYS_NO_DATE = 25L
private const val DAY_MS = 24L * 60 * 60 * 1000

/** How long to keep showing an unpaid bill that may have been paid some other way. */
private const val SHOW_UNPAID_DAYS = 75L

/** How long to keep showing a paid bill after its due date. */
private const val SHOW_PAID_DAYS = 7L

/**
 * The latest bill of each card in the user's categories, with payments since: unpaid ones first,
 * soonest due first, then recently paid ones. Older bills are left out.
 *
 * Payments are credits on the same card after the bill arrived. A credit that names no card counts
 * when the bank has bills for only one card ("Payment received towards your credit card"). A bank may
 * send the statement and the payment alert from different sender IDs, so cards are told apart by bank.
 */
fun UiState.cardBills(today: LocalDate): List<CardBill> {
    val billEntries = entries.filter { it.bill != null && categoryOf(it) != null }
    if (billEntries.isEmpty()) return emptyList()
    val cardsByBank = billEntries.groupBy { it.bank }.mapValues { (_, es) -> es.map { it.account }.toSet() }

    val out = billEntries.groupBy { it.bank to it.account }.map { (card, list) ->
        val (bank, account) = card
        // Newest first, as entries are.
        val latest = list.first()
        val bill = latest.bill!!
        var since = latest.sms.date
        var dueDate = bill.dueDate
        var minimum = bill.minimumDue
        for (older in list.drop(1)) {
            val b = older.bill!!
            // Another due date is another bill, even for the same total.
            val sameDate = if (dueDate != null && b.dueDate != null) b.dueDate == dueDate else null
            val days = if (sameDate == true) SAME_BILL_DAYS else SAME_BILL_DAYS_NO_DATE
            if (abs(b.totalDue - bill.totalDue) > 1.0 || sameDate == false || latest.sms.date - older.sms.date > days * DAY_MS) break
            since = older.sms.date
            dueDate = dueDate ?: b.dueDate
            minimum = minimum ?: b.minimumDue
        }
        val onlyCard = cardsByBank[bank]?.size == 1
        val paid = entries.filter { e ->
            val t = e.txn ?: return@filter false
            // A refund gives back spending; it is not a payment towards the bill.
            t.type == TxnType.CREDIT && !t.refund && t.currency == bill.currency && e.sms.date >= since &&
                e.bank == bank && (e.account == account || (onlyCard && e.account == null))
        }.withoutRepeats().sumOf { it.txn?.amount ?: 0.0 }
        CardBill(latest.cardKey(), bill.copy(dueDate = dueDate, minimumDue = minimum), since, paid)
    }

    val todayMs = today.toEpochDay() * DAY_MS
    return out.filter { b ->
        if (b.isPaid) {
            val until = b.bill.dueDate ?: localDate(b.since + 25 * DAY_MS)
            !until.plusDays(SHOW_PAID_DAYS).isBefore(today)
        } else {
            // Approximate, by day: time zones don't matter at this scale.
            todayMs - b.since <= SHOW_UNPAID_DAYS * DAY_MS
        }
    }.sortedWith(compareBy<CardBill> { it.isPaid }.thenBy { it.bill.dueDate ?: LocalDate.MAX })
}

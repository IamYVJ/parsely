package dev.parsely.app.model

import dev.parsely.app.parse.TxnType
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** A payment that recurs about once a month at one merchant, such as a streaming plan or a SIP. */
data class Subscription(
    /** Merchant key; see [Merchants.key]. */
    val key: String,
    /** The name as messages write it most often. */
    val name: String,
    /** The latest charge. */
    val amount: Double,
    val currency: String,
    /** The charges found, oldest first. */
    val charges: List<Entry>,
    /** When the next charge is expected: the last one plus the usual gap. */
    val next: LocalDate,
) {
    val last: LocalDate get() = localDate(charges.last().sms.date)

    /** Whether a charge is more than [LATE_DAYS] overdue, so the plan may have been cancelled. */
    fun mayHaveStopped(today: LocalDate): Boolean = ChronoUnit.DAYS.between(next, today) > LATE_DAYS

    companion object {
        const val MIN_CHARGES = 3
        const val MIN_GAP_DAYS = 25L
        const val MAX_GAP_DAYS = 35L
        /** How far the amount may move from one charge to the next, e.g. after a price change or tax. */
        const val AMOUNT_TOLERANCE = 0.10
        const val LATE_DAYS = 10L
        /** How long a subscription that may have stopped stays listed. */
        const val KEEP_STOPPED_DAYS = 120L
        /** How many of the merchant's charges in the run's span must belong to the run. */
        const val MIN_SHARE = 0.6
    }
}

/**
 * Subscriptions among the debits in this list: runs of at least [Subscription.MIN_CHARGES] charges
 * at one merchant, each 25 to 35 days after the one before and within 10% of its amount, that make up
 * most of what was paid there meanwhile (so frequent orders from one shop don't count). Active ones
 * first, by amount; then ones that may have stopped, kept for [Subscription.KEEP_STOPPED_DAYS].
 */
fun List<Entry>.subscriptions(today: LocalDate): List<Subscription> {
    val ids = if (any { it.transferWith != null }) mapTo(HashSet<Long>()) { it.sms.id } else emptySet()
    val debits = filter { e ->
        val t = e.txn
        t != null && t.type == TxnType.DEBIT && !t.counterparty.isNullOrBlank() &&
            !(e.transferWith != null && e.transferWith in ids)
    }
    val groups = Merchants.groups(debits.map { Merchants.key(it.txn!!.counterparty!!) })
    val found = debits
        .groupBy { (groups[Merchants.key(it.txn!!.counterparty!!)] ?: "") to it.txn!!.currency }
        .filterKeys { it.first.isNotEmpty() }
        .mapNotNull { (k, es) -> subscriptionOf(k.first, es.sortedBy { it.sms.date }) }
        .filter { ChronoUnit.DAYS.between(it.next, today) <= Subscription.KEEP_STOPPED_DAYS }
    val (stopped, active) = found.partition { it.mayHaveStopped(today) }
    return active.sortedByDescending { it.amount } + stopped.sortedByDescending { it.last }
}

/** The longest monthly run ending at one of the merchant's last few charges, if it is a subscription. */
private fun subscriptionOf(key: String, charges: List<Entry>): Subscription? {
    if (charges.size < Subscription.MIN_CHARGES) return null
    val run = charges.indices.reversed().take(3)
        .map { runEndingAt(charges, it) }
        .maxByOrNull { it.size } ?: return null
    if (run.size < Subscription.MIN_CHARGES) return null
    val inSpan = charges.count { it.sms.date >= run.first().sms.date && it.sms.date <= run.last().sms.date }
    if (run.size < Subscription.MIN_SHARE * inSpan) return null

    val days = run.map { localDate(it.sms.date) }
    val gaps = days.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b) }.sorted()
    val last = run.last()
    return Subscription(
        key = key,
        name = run.groupingBy { it.txn!!.counterparty!!.trim() }.eachCount().maxByOrNull { it.value }!!.key,
        amount = last.txn!!.amount,
        currency = last.txn.currency,
        charges = run,
        next = days.last().plusDays(gaps[gaps.size / 2]),
    )
}

/** Charges going back from [end], each about a month before the next and close to it in amount. */
private fun runEndingAt(charges: List<Entry>, end: Int): List<Entry> {
    val run = ArrayList<Entry>()
    var current = charges[end]
    run += current
    while (true) {
        val day = localDate(current.sms.date)
        val amount = current.txn!!.amount
        current = charges.asSequence()
            .filter { it.sms.date < current.sms.date }
            .filter { ChronoUnit.DAYS.between(localDate(it.sms.date), day) in Subscription.MIN_GAP_DAYS..Subscription.MAX_GAP_DAYS }
            .filter { abs(it.txn!!.amount - amount) <= Subscription.AMOUNT_TOLERANCE * amount }
            .minByOrNull { abs(ChronoUnit.DAYS.between(localDate(it.sms.date), day) - 30) }
            ?: break
        run += current
    }
    return run.reversed()
}

/** Subscriptions paid from the user's categories; see [subscriptions]. */
fun UiState.subscriptions(today: LocalDate): List<Subscription> =
    entries.filter { categoryOf(it) != null }.subscriptions(today)

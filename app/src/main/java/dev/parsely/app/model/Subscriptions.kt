package dev.parsely.app.model

import dev.parsely.app.parse.TxnType
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** How often a subscription is charged. */
enum class Cadence(
    /** How many days after one charge the next may come, and about when it does. */
    val gapDays: LongRange,
    val usualGap: Long,
    /** How many charges it takes to tell; a yearly plan is told from two, or it would take three years. */
    val minCharges: Int,
    /** How many days overdue a charge may be before the plan counts as maybe stopped. */
    val lateDays: Long,
) {
    MONTHLY(25L..35L, 30, 3, 10),
    QUARTERLY(80L..100L, 91, 3, 20),
    YEARLY(350L..380L, 365, 2, 30),
}

/** A payment that recurs every month, three months or year at one merchant, such as a streaming plan or a SIP. */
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
    val cadence: Cadence = Cadence.MONTHLY,
) {
    val last: LocalDate get() = localDate(charges.last().sms.date)

    /** Whether a charge is more than [Cadence.lateDays] overdue, so the plan may have been cancelled. */
    fun mayHaveStopped(today: LocalDate): Boolean = ChronoUnit.DAYS.between(next, today) > cadence.lateDays

    companion object {
        /** How far the amount may move from one charge to the next, e.g. after a price change or tax. */
        const val AMOUNT_TOLERANCE = 0.10
        /** How long a subscription that may have stopped stays listed. */
        const val KEEP_STOPPED_DAYS = 120L
        /** How many of the merchant's charges in the run's span must belong to the run. */
        const val MIN_SHARE = 0.6
    }
}

/**
 * Subscriptions among the debits in this list: runs of charges at one merchant, each about a month, three
 * months or a year (see [Cadence]) after the one before and within 10% of its amount, that make up most of
 * what was paid there meanwhile (so frequent orders from one shop don't count). Active ones first, the most
 * frequent on top and then by amount; then ones that may have stopped, kept for [Subscription.KEEP_STOPPED_DAYS].
 */
fun List<Entry>.subscriptions(today: LocalDate): List<Subscription> {
    val ids = transferIds()
    val debits = filter { e ->
        val t = e.txn
        t != null && t.type == TxnType.DEBIT && !t.counterparty.isNullOrBlank() &&
            !(e.transferWith != null && e.transferWith in ids)
    }
    val groups = Merchants.groups(debits.map { Merchants.key(it.txn!!.counterparty!!) })
    val found = debits
        .groupBy { (groups[Merchants.key(it.txn!!.counterparty!!)] ?: "") to it.txn!!.currency }
        .filterKeys { it.first.isNotEmpty() }
        .mapNotNull { (k, es) ->
            val charges = es.sortedBy { it.sms.date }
            // One plan per merchant; a monthly one that ended long ago can have become a yearly one.
            Cadence.entries.firstNotNullOfOrNull { c ->
                subscriptionOf(k.first, charges, c)
                    ?.takeIf { ChronoUnit.DAYS.between(it.next, today) <= Subscription.KEEP_STOPPED_DAYS }
            }
        }
    val (stopped, active) = found.partition { it.mayHaveStopped(today) }
    return active.sortedWith(compareBy<Subscription> { it.cadence }.thenByDescending { it.amount }) + stopped.sortedByDescending { it.last }
}

/** The longest run of this cadence ending at one of the merchant's last few charges, if it is a subscription. */
private fun subscriptionOf(key: String, charges: List<Entry>, cadence: Cadence): Subscription? {
    if (charges.size < cadence.minCharges) return null
    val run = charges.indices.reversed().take(3)
        .map { runEndingAt(charges, it, cadence) }
        .maxByOrNull { it.size } ?: return null
    if (run.size < cadence.minCharges) return null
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
        cadence = cadence,
    )
}

/** Charges going back from [end], each about one [cadence] before the next and close to it in amount. */
private fun runEndingAt(charges: List<Entry>, end: Int, cadence: Cadence): List<Entry> {
    val run = ArrayList<Entry>()
    var current = charges[end]
    run += current
    while (true) {
        val day = localDate(current.sms.date)
        val amount = current.txn!!.amount
        current = charges.asSequence()
            .filter { it.sms.date < current.sms.date }
            .filter { ChronoUnit.DAYS.between(localDate(it.sms.date), day) in cadence.gapDays }
            .filter { abs(it.txn!!.amount - amount) <= Subscription.AMOUNT_TOLERANCE * amount }
            .minByOrNull { abs(ChronoUnit.DAYS.between(localDate(it.sms.date), day) - cadence.usualGap) }
            ?: break
        run += current
    }
    return run.reversed()
}

/** Subscriptions paid from the user's categories; see [subscriptions]. */
fun UiState.subscriptions(today: LocalDate): List<Subscription> =
    categorised().subscriptions(today)

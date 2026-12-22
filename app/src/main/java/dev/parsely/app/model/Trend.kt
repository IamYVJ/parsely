package dev.parsely.app.model

import java.time.YearMonth

data class MonthPoint(val month: YearMonth, val amount: Double)

/** Spending per month in one currency, oldest first. */
data class Trend(val currency: String, val points: List<MonthPoint>, val otherCurrencies: Boolean)

/**
 * Money spent in each of the [months] months up to [end], in one currency; see [mainCurrency].
 * Transfers between accounts that are both in [entries] are left out, as in [totals].
 */
fun monthlySpent(entries: List<Entry>, end: YearMonth, months: Int): Trend {
    val range = (months - 1 downTo 0).map { end.minusMonths(it.toLong()) }
    val first = range.first()
    val byMonth = entries.filter { it.txn != null }
        .groupBy { yearMonth(it.sms.date) }
        .filterKeys { it >= first && it <= end }
        .mapValues { it.value.totals() }
    val currency = mainCurrency(
        byMonth.values.flatMap { it.spent.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() },
    ) ?: "INR"
    val others = byMonth.values.any { t -> t.spent.keys.any { it != currency } }
    return Trend(currency, range.map { MonthPoint(it, byMonth[it]?.spent?.get(currency) ?: 0.0) }, others)
}

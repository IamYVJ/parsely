package dev.parsely.app.model

import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** The stretch of time a screen shows: a month, a year, a financial year, a range of days, or all time. */
sealed interface Period {
    /** The first and last day, or null for all time. */
    val first: LocalDate?
    val last: LocalDate?

    /** A string that [Period.parse] turns back into this period, for saving screen state. */
    val key: String

    /** The period before, of the same kind and length; null for all time. */
    fun previous(): Period?

    /** The period after, of the same kind and length; null for all time. */
    fun next(): Period?

    data class Month(val month: YearMonth) : Period {
        override val first: LocalDate get() = month.atDay(1)
        override val last: LocalDate get() = month.atEndOfMonth()
        override val key get() = month.toString()
        override fun previous() = Month(month.minusMonths(1))
        override fun next() = Month(month.plusMonths(1))
    }

    data class InYear(val year: Int) : Period {
        override val first: LocalDate get() = LocalDate.of(year, 1, 1)
        override val last: LocalDate get() = LocalDate.of(year, 12, 31)
        override val key get() = "y$year"
        override fun previous() = InYear(year - 1)
        override fun next() = InYear(year + 1)
    }

    /** India's financial year: from 1 April of [start] to 31 March of the year after. */
    data class FinancialYear(val start: Int) : Period {
        override val first: LocalDate get() = LocalDate.of(start, 4, 1)
        override val last: LocalDate get() = LocalDate.of(start + 1, 3, 31)
        override val key get() = "f$start"
        override fun previous() = FinancialYear(start - 1)
        override fun next() = FinancialYear(start + 1)

        companion object {
            /** The financial year [day] is in. */
            fun of(day: LocalDate) = FinancialYear(if (day.monthValue >= 4) day.year else day.year - 1)
        }
    }

    /** The days from [first] to [last], both included. */
    data class Range(override val first: LocalDate, override val last: LocalDate) : Period {
        init { require(!last.isBefore(first)) { "a range ends after it starts" } }
        private val days get() = ChronoUnit.DAYS.between(first, last) + 1
        override val key get() = "r$first..$last"
        override fun previous() = Range(first.minusDays(days), last.minusDays(days))
        override fun next() = Range(first.plusDays(days), last.plusDays(days))
    }

    data object AllTime : Period {
        override val first: LocalDate? get() = null
        override val last: LocalDate? get() = null
        override val key get() = "all"
        override fun previous(): Period? = null
        override fun next(): Period? = null
    }

    /** Whether the message received at [millis] falls in this period. */
    fun contains(millis: Long): Boolean {
        val f = first ?: return true
        val d = localDate(millis)
        return !d.isBefore(f) && !d.isAfter(last!!)
    }

    /** Whether any of this period has happened by [today]; a period wholly in the future has nothing to show. */
    fun startedBy(today: LocalDate): Boolean = first?.let { !it.isAfter(today) } ?: true

    /** The month a six-month spending chart ends at: this period's last month, but not after [today]'s. */
    fun chartEnd(today: LocalDate): YearMonth {
        val end = last?.let { YearMonth.from(it) } ?: YearMonth.from(today)
        return minOf(end, YearMonth.from(today))
    }

    /** The month, when this period is exactly one; budgets are per month. */
    val budgetMonth: YearMonth? get() = (this as? Month)?.month

    companion object {
        fun thisMonth(today: LocalDate = LocalDate.now()): Period = Month(YearMonth.from(today))

        /** The period [key] names; this month when it names none. */
        fun parse(key: String?, today: LocalDate = LocalDate.now()): Period = runCatching {
            when {
                key == null -> thisMonth(today)
                key == "all" -> AllTime
                key.startsWith("y") -> InYear(Year.parse(key.drop(1)).value)
                key.startsWith("f") -> FinancialYear(Year.parse(key.drop(1)).value)
                key.startsWith("r") -> key.drop(1).split("..").let { (a, b) -> Range(LocalDate.parse(a), LocalDate.parse(b)) }
                else -> Month(YearMonth.parse(key))
            }
        }.getOrElse { thisMonth(today) }
    }
}

/** The entries received in [period]. */
fun List<Entry>.inPeriod(period: Period): List<Entry> = if (period == Period.AllTime) this else filter { period.contains(it.sms.date) }

package dev.parsely.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class PeriodTest {
    private val today = LocalDate.of(2026, 12, 20)
    private fun at(d: LocalDate, h: Int = 12) = d.atTime(h, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun keysRoundTrip() {
        val all = listOf(
            Period.Month(YearMonth.of(2026, 3)),
            Period.InYear(2025),
            Period.Range(LocalDate.of(2026, 1, 5), LocalDate.of(2026, 2, 10)),
            Period.AllTime,
        )
        for (p in all) assertEquals(p, Period.parse(p.key, today))
        assertEquals(Period.thisMonth(today), Period.parse(null, today))
        assertEquals(Period.thisMonth(today), Period.parse("junk", today))
        assertEquals(Period.thisMonth(today), Period.parse("r2026-02-10..2026-01-05", today)) // backwards
    }

    @Test fun rangesIncludeBothEndDays() {
        val r = Period.Range(LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 10))
        assertTrue(r.contains(at(LocalDate.of(2026, 1, 5), 0)))
        assertTrue(r.contains(at(LocalDate.of(2026, 1, 10), 23)))
        assertFalse(r.contains(at(LocalDate.of(2026, 1, 11), 0)))
        assertFalse(r.contains(at(LocalDate.of(2026, 1, 4), 23)))
    }

    @Test fun stepsKeepTheKindAndLength() {
        assertEquals(Period.Month(YearMonth.of(2026, 1)), Period.Month(YearMonth.of(2025, 12)).next())
        assertEquals(Period.InYear(2025), Period.InYear(2026).previous())
        val r = Period.Range(LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 10)) // six days
        assertEquals(Period.Range(LocalDate.of(2026, 1, 11), LocalDate.of(2026, 1, 16)), r.next())
        assertEquals(Period.Range(LocalDate.of(2025, 12, 30), LocalDate.of(2026, 1, 4)), r.previous())
        assertNull(Period.AllTime.next())
    }

    @Test fun chartEndsAtThePeriodButNotInTheFuture() {
        assertEquals(YearMonth.of(2025, 12), Period.InYear(2025).chartEnd(today))
        assertEquals(YearMonth.of(2026, 12), Period.InYear(2026).chartEnd(today))
        assertEquals(YearMonth.of(2026, 12), Period.AllTime.chartEnd(today))
        assertEquals(YearMonth.of(2026, 2), Period.Range(LocalDate.of(2026, 1, 5), LocalDate.of(2026, 2, 10)).chartEnd(today))
    }

    @Test fun onlyAMonthHasABudgetMonth() {
        assertEquals(YearMonth.of(2026, 3), Period.Month(YearMonth.of(2026, 3)).budgetMonth)
        assertNull(Period.InYear(2026).budgetMonth)
        assertNull(Period.AllTime.budgetMonth)
    }

    @Test fun startedBy() {
        assertTrue(Period.Month(YearMonth.of(2026, 12)).startedBy(today))
        assertFalse(Period.Month(YearMonth.of(2027, 1)).startedBy(today))
        assertTrue(Period.AllTime.startedBy(today))
    }

    @Test fun aFinancialYearRunsFromAprilToMarch() {
        val fy = Period.FinancialYear(2026)
        assertEquals(LocalDate.of(2026, 4, 1), fy.first)
        assertEquals(LocalDate.of(2027, 3, 31), fy.last)
        assertEquals(fy, Period.FinancialYear.of(LocalDate.of(2026, 4, 1)))
        assertEquals(fy, Period.FinancialYear.of(LocalDate.of(2027, 3, 31)))
        assertEquals(Period.FinancialYear(2025), Period.FinancialYear.of(LocalDate.of(2026, 3, 31)))
        assertEquals(fy, Period.parse(fy.key))
        assertEquals(Period.FinancialYear(2025), fy.previous())
        assertEquals(Period.FinancialYear(2027), fy.next())
        assertEquals(null, fy.budgetMonth)
    }

    @Test fun aFinancialYearHoldsItsFirstAndLastDayOnly() {
        fun at(d: LocalDate) = d.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val fy = Period.FinancialYear(2026)
        assertFalse(fy.contains(at(LocalDate.of(2026, 3, 31))))
        assertTrue(fy.contains(at(LocalDate.of(2026, 4, 1))))
        assertTrue(fy.contains(at(LocalDate.of(2027, 3, 31))))
        assertFalse(fy.contains(at(LocalDate.of(2027, 4, 1))))
    }
}

package dev.parsely.app.model

import dev.parsely.app.data.Sms
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SubscriptionsTest {
    private val today = LocalDate.of(2026, 12, 20)
    private var nextId = 1L
    private fun at(d: LocalDate) = d.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun pay(d: LocalDate, merchant: String, amount: Double, type: TxnType = TxnType.DEBIT) = Entry(
        sms = Sms(nextId++, "HDFCBK", "", at(d)),
        senderKey = "HDFCBK",
        account = "XX1",
        txn = Transaction(type, amount, "INR", merchant, "XX1", null),
    )

    /** One charge on [day] of each of the [n] months up to [last]. */
    private fun monthly(merchant: String, amount: Double, n: Int, last: LocalDate, day: Int = last.dayOfMonth) =
        (n - 1 downTo 0).map { pay(last.minusMonths(it.toLong()).withDayOfMonth(day), merchant, amount) }

    @Test fun findsAMonthlyPlanAndItsNextCharge() {
        val s = monthly("NETFLIX", 649.0, 4, LocalDate.of(2026, 12, 5)).subscriptions(today).single()
        assertEquals("NETFLIX", s.name)
        assertEquals(649.0, s.amount, 0.001)
        assertEquals(4, s.charges.size)
        assertEquals(LocalDate.of(2027, 1, 4), s.next) // the usual gap is 30 days
        assertFalse(s.mayHaveStopped(today))
    }

    @Test fun spellingsAndSmallPriceChangesCount() {
        val list = listOf(
            pay(LocalDate.of(2026, 9, 3), "Spotify India", 119.0),
            pay(LocalDate.of(2026, 10, 3), "SPOTIFY", 119.0),
            pay(LocalDate.of(2026, 11, 3), "Spotify", 129.0),
        )
        val s = list.subscriptions(today).single()
        assertEquals(129.0, s.amount, 0.001)
    }

    @Test fun twoChargesAreNotEnough() {
        assertEquals(emptyList<Subscription>(), monthly("NETFLIX", 649.0, 2, LocalDate.of(2026, 12, 5)).subscriptions(today))
    }

    @Test fun differentAmountsAreNotASubscription() {
        val list = listOf(
            pay(LocalDate.of(2026, 9, 3), "Amazon", 500.0),
            pay(LocalDate.of(2026, 10, 3), "Amazon", 1500.0),
            pay(LocalDate.of(2026, 11, 3), "Amazon", 300.0),
        )
        assertEquals(emptyList<Subscription>(), list.subscriptions(today))
    }

    @Test fun frequentOrdersAreNotASubscription() {
        // About ₹300 every few days: a monthly run can be picked out, but it is a small share.
        val list = (0 until 30).map { pay(LocalDate.of(2026, 9, 1).plusDays(it * 3L), "Swiggy", 300.0) }
        assertEquals(emptyList<Subscription>(), list.subscriptions(today))
    }

    @Test fun overdueMayHaveStoppedAndOldOnesDropOut() {
        val late = monthly("GYM", 1500.0, 3, LocalDate.of(2026, 10, 1)) // next ~31 Oct, 50 days ago
        val gone = monthly("OLDAPP", 99.0, 3, LocalDate.of(2026, 3, 1))
        val active = monthly("NETFLIX", 649.0, 3, LocalDate.of(2026, 12, 5))
        val subs = (late + gone + active).subscriptions(today)
        assertEquals(listOf("NETFLIX", "GYM"), subs.map { it.name })
        assertTrue(subs[1].mayHaveStopped(today))
    }

    @Test fun creditsDoNotCount() {
        val list = (2 downTo 0).map { pay(LocalDate.of(2026, 12, 1).minusMonths(it.toLong()), "Employer", 50000.0, TxnType.CREDIT) }
        assertEquals(emptyList<Subscription>(), list.subscriptions(today))
    }

    @Test fun findsAQuarterlyPlan() {
        val list = listOf(6L, 3L, 0L).map { pay(LocalDate.of(2026, 11, 10).minusMonths(it), "ACT Fibernet", 2400.0) }
        val s = list.subscriptions(today).single()
        assertEquals(Cadence.QUARTERLY, s.cadence)
        assertEquals(LocalDate.of(2027, 2, 10), s.next)
        assertEquals(emptyList<Subscription>(), list.drop(1).subscriptions(today)) // two could be chance
    }

    @Test fun findsAYearlyPlanFromTwoCharges() {
        val list = listOf(pay(LocalDate.of(2025, 11, 2), "Amazon Prime", 1499.0), pay(LocalDate.of(2026, 11, 2), "Amazon Prime", 1499.0))
        val s = list.subscriptions(today).single()
        assertEquals(Cadence.YEARLY, s.cadence)
        assertEquals(LocalDate.of(2027, 11, 2), s.next)
        assertEquals(emptyList<Subscription>(), list.take(1).subscriptions(today))
    }

    @Test fun aShopUsedInBetweenIsNotAYearlyPlan() {
        val list = listOf(LocalDate.of(2025, 11, 2) to 1499.0, LocalDate.of(2026, 2, 9) to 300.0, LocalDate.of(2026, 6, 20) to 720.0, LocalDate.of(2026, 11, 2) to 1499.0)
            .map { (d, a) -> pay(d, "Amazon", a) }
        assertEquals(emptyList<Subscription>(), list.subscriptions(today))
    }

    @Test fun aLongMonthlyPlanStaysMonthly() {
        val s = monthly("NETFLIX", 649.0, 26, LocalDate.of(2026, 12, 5)).subscriptions(today).single()
        assertEquals(Cadence.MONTHLY, s.cadence)
        assertEquals(26, s.charges.size)
    }

    @Test fun aRarerPlanMayBeLaterBeforeItCountsAsStopped() {
        val yearly = Subscription("K", "K", 1.0, "INR", listOf(pay(today, "K", 1.0)), today.minusDays(25), Cadence.YEARLY)
        assertFalse(yearly.mayHaveStopped(today))
        assertFalse(yearly.copy(next = today.minusDays(30)).mayHaveStopped(today))
        assertTrue(yearly.copy(next = today.minusDays(31)).mayHaveStopped(today))
        assertTrue(yearly.copy(cadence = Cadence.QUARTERLY).mayHaveStopped(today))
    }

    @Test fun theMostFrequentComeFirst() {
        val list = monthly("NETFLIX", 199.0, 3, LocalDate.of(2026, 12, 5)) + monthly("SIP", 5000.0, 3, LocalDate.of(2026, 12, 7)) +
            listOf(pay(LocalDate.of(2025, 11, 2), "LIC", 30000.0), pay(LocalDate.of(2026, 11, 2), "LIC", 30000.0))
        assertEquals(listOf("SIP", "NETFLIX", "LIC"), list.subscriptions(today).map { it.name })
    }
}

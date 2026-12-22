package dev.parsely.app.model

import dev.parsely.app.data.Category
import dev.parsely.app.data.Sms
import dev.parsely.app.parse.Bill
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardBillsTest {
    private val today = LocalDate.of(2026, 12, 20)
    private fun at(d: LocalDate): Long = d.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private var nextId = 1L
    private fun bill(day: LocalDate, total: Double, due: LocalDate?, account: String? = "XX1234", sender: String = "HDFCBK", min: Double? = null) =
        Entry(
            sms = Sms(nextId++, sender, "bill", at(day)),
            senderKey = sender,
            account = account,
            txn = null,
            bill = Bill(account, total, min, "INR", due),
        )

    private fun credit(day: LocalDate, amount: Double, account: String? = "XX1234", sender: String = "HDFCBK", refund: Boolean = false) = Entry(
        sms = Sms(nextId++, sender, "credit", at(day)),
        senderKey = sender,
        account = account,
        txn = Transaction(TxnType.CREDIT, amount, "INR", null, account, null, refund = refund),
    )

    /** Entries newest first, as the inbox gives them. */
    private fun state(vararg entries: Entry) = UiState(
        entries = entries.sortedByDescending { it.sms.date },
        tags = mapOf("HDFCBK" to "c", "HSBCIN" to "c"),
        categories = listOf(Category("c", "Cards")),
    )

    @Test fun unpaidBill() {
        val b = state(bill(today.minusDays(5), 5000.0, today.plusDays(10), min = 250.0)).cardBills(today).single()
        assertEquals("HDFCBK|XX1234", b.cardKey)
        assertFalse(b.isPaid)
        assertEquals(5000.0, b.left, 0.001)
        assertEquals(10L, b.daysLeft(today))
        assertEquals(250.0, b.bill.minimumDue!!, 0.001)
    }

    @Test fun creditsAfterTheBillPayItOff() {
        val s = state(
            credit(today.minusDays(10), 9999.0), // before the bill: doesn't count
            bill(today.minusDays(5), 5000.0, today.plusDays(10)),
            credit(today.minusDays(3), 2000.0),
            credit(today.minusDays(1), 3000.0),
        )
        val b = s.cardBills(today).single()
        assertEquals(5000.0, b.paid, 0.001)
        assertTrue(b.isPaid)
    }

    @Test fun partPayment() {
        val b = state(bill(today.minusDays(5), 5000.0, today.plusDays(10)), credit(today.minusDays(1), 1500.0))
            .cardBills(today).single()
        assertFalse(b.isPaid)
        assertEquals(3500.0, b.left, 0.001)
    }

    @Test fun creditsOnAnotherCardDoNotCount() {
        val b = state(bill(today.minusDays(5), 5000.0, today.plusDays(10)), credit(today.minusDays(1), 5000.0, account = "XX9999"))
            .cardBills(today).single()
        assertFalse(b.isPaid)
    }

    @Test fun aCreditNamingNoCardCountsWhenTheSenderHasOneCard() {
        val b = state(bill(today.minusDays(5), 5000.0, today.plusDays(10)), credit(today.minusDays(1), 5000.0, account = null))
            .cardBills(today).single()
        assertTrue(b.isPaid)
    }

    @Test fun oneBanksSenderIdsShareACard() {
        // Statement from HDFCBK, a reminder and the payment alert from HDFCBN: one bill, paid.
        val entries = state(
            bill(today.minusDays(10), 5000.0, today.plusDays(10)),
            bill(today.minusDays(4), 5000.0, today.plusDays(10), sender = "HDFCBN"),
            credit(today.minusDays(3), 5000.0, sender = "HDFCBN"),
        ).entries
        val s = state(*entries.toTypedArray()).copy(tags = mapOf("HDFCBK" to "c", "HDFCBN" to "c"))
        val b = s.cardBills(today).single()
        assertTrue(b.isPaid)
        assertEquals("HDFCBN|XX1234", b.cardKey)
    }

    @Test fun anotherBanksCardWithTheSameNumberStaysApart() {
        val s = state(
            bill(today.minusDays(10), 5000.0, today.plusDays(10)),
            credit(today.minusDays(3), 5000.0, sender = "HSBCIN"),
        )
        assertFalse(s.cardBills(today).single().isPaid)
    }

    @Test fun aReminderAfterPaymentKeepsTheBillPaid() {
        // Statement, payment, then a reminder for the same amount: still paid.
        val b = state(
            bill(today.minusDays(12), 5000.0, today.plusDays(3)),
            credit(today.minusDays(6), 5000.0),
            bill(today.minusDays(2), 5000.0, null),
        ).cardBills(today).single()
        assertTrue(b.isPaid)
        assertEquals(today.plusDays(3), b.bill.dueDate)
    }

    @Test fun nextMonthsBillForTheSameTotalIsNotPaidByLastMonthsPayment() {
        val b = state(
            bill(today.minusDays(35), 999.0, today.minusDays(15)),
            credit(today.minusDays(19), 999.0),
            bill(today.minusDays(5), 999.0, today.plusDays(15)),
        ).cardBills(today).single()
        assertFalse(b.isPaid)
        assertEquals(today.plusDays(15), b.bill.dueDate)
    }

    @Test fun billsForTheSameTotalWithNoDueDateAreAMonthApart() {
        val b = state(
            bill(today.minusDays(62), 999.0, null),
            bill(today.minusDays(32), 999.0, null),
            credit(today.minusDays(20), 999.0),
            bill(today.minusDays(2), 999.0, null),
        ).cardBills(today).single()
        assertFalse(b.isPaid)
    }

    @Test fun aLateReminderWithTheSameDueDateIsTheSameBill() {
        val b = state(
            bill(today.minusDays(30), 999.0, today.minusDays(8)),
            credit(today.minusDays(9), 999.0),
            bill(today.minusDays(3), 999.0, today.minusDays(8)),
        ).cardBills(today)
        assertTrue(b.all { it.isPaid })
    }

    @Test fun onlyTheLatestBillPerCard() {
        val b = state(
            bill(today.minusDays(40), 3000.0, today.minusDays(20)),
            bill(today.minusDays(5), 5000.0, today.plusDays(10)),
        ).cardBills(today).single()
        assertEquals(5000.0, b.bill.totalDue, 0.001)
    }

    @Test fun unpaidFirstSoonestDueFirstThenPaid() {
        val s = state(
            bill(today.minusDays(5), 100.0, today.plusDays(10), account = "XX0001"),
            bill(today.minusDays(5), 200.0, today.plusDays(2), account = "XX0002"),
            bill(today.minusDays(5), 300.0, today.plusDays(1), account = "XX0003"),
            credit(today.minusDays(1), 300.0, account = "XX0003"),
        )
        assertEquals(listOf("HDFCBK|XX0002", "HDFCBK|XX0001", "HDFCBK|XX0003"), s.cardBills(today).map { it.cardKey })
    }

    @Test fun refundsAreNotPayments() {
        val s = state(
            bill(today.minusDays(5), 5000.0, today.plusDays(10)),
            credit(today.minusDays(3), 800.0, refund = true),
            credit(today.minusDays(1), 1000.0),
        )
        assertEquals(1000.0, s.cardBills(today).single().paid, 0.001)
    }

    @Test fun oldBillsAreLeftOut() {
        // Paid long ago, and unpaid but far in the past.
        val s = state(
            bill(today.minusDays(60), 100.0, today.minusDays(40), account = "XX0001"),
            credit(today.minusDays(45), 100.0, account = "XX0001"),
            bill(today.minusDays(100), 200.0, today.minusDays(80), account = "XX0002"),
        )
        assertTrue(s.cardBills(today).isEmpty())
    }

    @Test fun untaggedSendersAreLeftOut() {
        assertTrue(state(bill(today.minusDays(5), 100.0, today.plusDays(5), sender = "OTHERB")).cardBills(today).isEmpty())
    }
}

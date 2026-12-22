package dev.parsely.app.model

import dev.parsely.app.data.Category
import dev.parsely.app.data.Correction
import dev.parsely.app.data.Sms
import dev.parsely.app.parse.SenderKey
import dev.parsely.app.parse.TransactionParser
import dev.parsely.app.parse.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CorrectionsTest {
    private fun e(id: Long, address: String, body: String, date: Long = 1000 + id): Entry {
        val key = SenderKey.of(address)
        val txn = TransactionParser.parse(body, key)
        return Entry(Sms(id, address, body, date), key, txn?.account, txn)
    }

    private fun state(list: List<Entry>, corrections: Map<String, Correction> = emptyMap()) = UiState(
        entries = linkEntries(list, corrections),
        tags = mapOf("ICICIB" to "c", "ICICIT" to "c"),
        categories = listOf(Category("c", "ICICI")),
        corrections = corrections,
    )

    private val shop = e(1, "AD-ICICIB-S", "INR 640.00 spent using ICICI Bank Card XX2211 on 05-Dec-26 on SWIGGY.")

    @Test fun notATransactionLeavesTheTotals() {
        val before = state(listOf(shop))
        val after = state(listOf(shop), before.correctionsWith(before.entries[0], Correction(ignored = true)))
        assertEquals(0, after.entriesFor("c").totals().count)
        assertEquals(1, after.entriesFor("c").size) // still there, as a message
        // And back again.
        assertEquals(emptyMap<String, Correction>(), after.correctionsWith(after.entries[0], null))
    }

    @Test fun directionAndAmountCanBeChanged() {
        val t = shop.txn!!
        val c = Correction.between(t, TxnType.CREDIT, 64.0)!!
        val s = state(listOf(shop), mapOf(shop.sms.key to c))
        assertEquals(mapOf("INR" to 64.0), s.entriesFor("c").totals().received)
        assertEquals(emptyMap<String, Double>(), s.entriesFor("c").totals().spent)
        assertEquals(t, s.entries[0].original)
        assertEquals("SWIGGY", s.entries[0].txn!!.counterparty)
    }

    @Test fun savingWhatWasReadIsNoCorrection() {
        assertNull(Correction.between(shop.txn!!, TxnType.DEBIT, 640.0))
        assertEquals(Correction(amount = 641.0), Correction.between(shop.txn!!, TxnType.DEBIT, 641.0))
    }

    @Test fun aRefundTurnedRoundIsNoRefund() {
        val r = e(2, "AD-ICICIB-S", "Refund of Rs 799.00 from FLIPKART has been credited to your card ending 1234.").txn!!
        assertEquals(false, Correction(type = TxnType.DEBIT).applyTo(r)!!.refund)
        assertEquals(true, Correction(amount = 700.0).applyTo(r)!!.refund)
    }

    @Test fun itSurvivesTheMessageGettingANewId() {
        val moved = e(77, "VM-ICICIB-T", shop.sms.body, shop.sms.date)
        assertEquals(shop.sms.key, moved.sms.key)
        assertEquals(0, state(listOf(moved), mapOf(shop.sms.key to Correction(ignored = true))).entriesFor("c").totals().count)
        // The same words at another time, or from someone else, are another message.
        assertNotEquals(shop.sms.key, e(1, "AD-ICICIB-S", shop.sms.body, 5).sms.key)
        assertNotEquals(shop.sms.key, e(1, "AD-HDFCBK-S", shop.sms.body, shop.sms.date).sms.key)
    }

    @Test fun itHoldsForEveryMessageAboutThePayment() {
        val a = e(1, "AD-ICICIB-S", "ICICI Bank Acct XX123 debited for Rs 300.00 on 05-Dec-26; PRIYA S credited. UPI:434512349876.")
        val b = e(2, "AD-ICICIT-S", "Rs 300.00 debited from ICICI Bank Acct XX123 on 05-Dec-26 to PRIYA S. UPI Ref 434512349876.")
        val s0 = state(listOf(a, b))
        val ignored = state(listOf(a, b), s0.correctionsWith(s0.entries[0], Correction(ignored = true)))
        assertEquals(0, ignored.entriesFor("c").totals().count)
        // A new amount doesn't split them into two payments, and correcting the other one replaces the first.
        val changed = state(listOf(a, b), ignored.correctionsWith(ignored.entries[1], Correction(amount = 350.0)))
        assertEquals(1, changed.corrections.size)
        assertEquals(mapOf("INR" to 350.0), changed.entriesFor("c").totals().spent)
        assertEquals(1, changed.entriesFor("c").totals().count)
    }

    @Test fun aCorrectedAmountIsUsedForPairing() {
        val debit = e(1, "AD-ICICIB-S", "Rs 90.00 debited from ICICI Bank Acct XX123 on 05-Dec-26.")
        val credit = e(2, "AD-KOTAKB-S", "Rs.900.00 credited to your Kotak Bank AC X5678 on 05-12-26")
        assertNull(linkEntries(listOf(debit, credit))[0].transferWith)
        assertEquals(2L, linkEntries(listOf(debit, credit), mapOf(debit.sms.key to Correction(amount = 900.0)))[0].transferWith)
    }
}

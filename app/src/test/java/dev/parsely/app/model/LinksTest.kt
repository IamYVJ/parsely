package dev.parsely.app.model

import dev.parsely.app.data.Sms
import dev.parsely.app.parse.SenderKey
import dev.parsely.app.parse.TransactionParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** From message text to totals: made-up messages in the shapes banks use. */
class LinksTest {
    private val hour = 60 * 60 * 1000L
    private var nextId = 1L

    private fun e(address: String, hours: Long, body: String): Entry {
        val key = SenderKey.of(address)
        val txn = TransactionParser.parse(body, key)
        return Entry(Sms(nextId++, address, body, hours * hour), key, txn?.account, txn)
    }

    @Test fun aCardBillPaymentIsNotSpending() {
        val list = linkEntries(
            listOf(
                e("AD-INDUSB-S", 0, "INR 12,000.00 spent on your IndusInd Bank Credit Card ending 7777 at CROMA on 20-11-26"),
                e("AD-HDFCBK-S", 300, "Rs.12000.00 debited from A/c XX1234 on 04-12-26 to VPA cred@axisb"),
                e("AD-INDUSB-S", 301, "Dear Customer, thank you for your Payment of INR 12,000.00 towards your IndusInd Bank Credit Card on 04/12/2026 - IndusInd Bank"),
            ),
        )
        val t = list.totals()
        assertEquals(mapOf("INR" to 12000.0), t.spent)
        assertEquals(emptyMap<String, Double>(), t.received)
        assertEquals(mapOf("INR" to 12000.0), t.moved)
    }

    @Test fun aPurchaseThenAPaymentOnOneCardStaysSpending() {
        val list = linkEntries(
            listOf(
                e("AD-INDUSB-S", 0, "INR 12,000.00 spent on your IndusInd Bank Credit Card ending 7777 at CROMA on 20-11-26"),
                e("AD-INDUSB-S", 5, "Dear Customer, thank you for your Payment of INR 12,000.00 towards your IndusInd Bank Credit Card on 20/11/2026 - IndusInd Bank"),
            ),
        )
        assertNull(list[0].transferWith)
        assertEquals(mapOf("INR" to 12000.0), list.totals().spent)
    }

    @Test fun savingsAndCardAtOneBank() {
        val list = linkEntries(
            listOf(
                e("AD-AXISBK-S", 0, "INR 9,999.00 debited from A/c no. XX1234 on 05-12-26 towards Credit Card payment."),
                e("AD-AXISBK-S", 1, "Payment of INR 9,999.00 has been received towards your Axis Bank Credit Card on 05-12-26."),
            ),
        )
        assertNull(list[0].txn!!.counterparty)
        assertEquals(mapOf("INR" to 9999.0), list.totals().moved)
    }
}

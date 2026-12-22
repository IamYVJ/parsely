package dev.parsely.app.model

import dev.parsely.app.data.Sms
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RefundTotalsTest {
    private val day = 24 * 60 * 60 * 1000L
    private var nextId = 1L
    private fun e(
        type: TxnType, amount: Double, d: Long, merchant: String? = null, account: String = "XX1",
        sender: String = "HDFCBK", refund: Boolean = false,
    ) = Entry(
        sms = Sms(nextId++, sender, "", d * day),
        senderKey = sender,
        account = account,
        txn = Transaction(type, amount, "INR", merchant, account, null, refund = refund),
    )

    @Test fun aRefundIsLinkedToItsPurchase() {
        val buy = e(TxnType.DEBIT, 799.0, 0, "Flipkart")
        val back = e(TxnType.CREDIT, 799.0, 5, refund = true)
        val (b, r) = linkEntries(listOf(buy, back))
        assertEquals(799.0, b.refunded, 0.001)
        assertEquals(buy.sms.id, r.refundOf!!.id)
        assertEquals("Flipkart", r.refundOf!!.merchant)
        assertEquals("Flipkart", r.spendName)
    }

    @Test fun aRefundWithoutACardTakesItsPurchasesCard() {
        val buy = e(TxnType.DEBIT, 500.0, 0, "Flipkart", account = "XX9")
        val back = Entry(Sms(99, "HDFCBK", "", 3 * day), "HDFCBK", null, Transaction(TxnType.CREDIT, 500.0, "INR", null, null, null, refund = true))
        assertEquals("XX9", linkEntries(listOf(buy, back))[1].account)
    }

    @Test fun aRefundIsNeverATransfer() {
        // An equal debit on another account, a day away, would look like a transfer.
        val buy = e(TxnType.DEBIT, 500.0, 0, "Flipkart")
        val other = e(TxnType.DEBIT, 500.0, 4, "Rent", account = "XX2")
        val back = e(TxnType.CREDIT, 500.0, 5, refund = true)
        val linked = linkEntries(listOf(buy, other, back))
        assertNull(linked[1].transferWith)
        assertNull(linked[2].transferWith)
        assertEquals(buy.sms.id, linked[2].refundOf!!.id)
    }

    @Test fun aMatchedRefundLowersSpentAndIsNotReceived() {
        val list = linkEntries(
            listOf(
                e(TxnType.DEBIT, 1000.0, 0, "Flipkart"),
                e(TxnType.DEBIT, 300.0, 1, "Zomato"),
                e(TxnType.CREDIT, 400.0, 5, "Flipkart", refund = true),
                e(TxnType.CREDIT, 50.0, 6, "Income tax", refund = true), // no purchase: stays received
                e(TxnType.CREDIT, 2000.0, 7, "Salary"),
            ),
        )
        val t = list.totals()
        assertEquals(900.0, t.spent["INR"]!!, 0.001)
        assertEquals(2050.0, t.received["INR"]!!, 0.001)
        assertEquals(400.0, t.refunded["INR"]!!, 0.001)
        assertEquals(5, t.count)
    }

    @Test fun spentNeverGoesBelowZero() {
        // The purchase was last month; only the refund is in this month's list.
        val list = linkEntries(listOf(e(TxnType.DEBIT, 1000.0, 0, "Flipkart"), e(TxnType.CREDIT, 1000.0, 40, refund = true)))
        assertEquals(0.0, list.drop(1).totals().spent["INR"]!!, 0.001)
    }

    @Test fun whatARefundLeavesOverIsKept() {
        // 5,000 spent in one month, refunded in the next, where 1,000 was spent.
        val list = linkEntries(
            listOf(
                e(TxnType.DEBIT, 5000.0, 0, "Croma"),
                e(TxnType.CREDIT, 5000.0, 35, "Croma", refund = true),
                e(TxnType.DEBIT, 1000.0, 36, "Swiggy"),
            ),
        )
        val first = list.take(1).totals()
        val second = list.drop(1).totals()
        val both = list.totals()
        assertEquals(0.0, second.spent["INR"]!!, 0.001)
        assertEquals(4000.0, second.refundedOver["INR"]!!, 0.001)
        assertEquals(both.spent["INR"]!!, first.spent["INR"]!! + second.spent["INR"]!! - second.refundedOver["INR"]!!, 0.001)
        assertEquals(emptyMap<String, Double>(), both.refundedOver)
    }

    @Test fun refundsComeOffTheirMerchant() {
        val list = linkEntries(
            listOf(
                e(TxnType.DEBIT, 1000.0, 0, "Flipkart"),
                e(TxnType.DEBIT, 600.0, 1, "Zomato"),
                e(TxnType.DEBIT, 200.0, 2, "Swiggy"),
                e(TxnType.CREDIT, 400.0, 5, "FLIPKART", refund = true),
                e(TxnType.CREDIT, 200.0, 6, refund = true), // Swiggy's, refunded in full
            ),
        )
        val top = list.topMerchants()
        assertEquals(listOf("Flipkart", "Zomato"), top.map { it.name })
        assertEquals(600.0, top[0].amount, 0.001)
        assertEquals(1, top[0].count)
        assertEquals(true, list[3].isMerchant(top[0].key))
    }

    @Test fun searchingAMerchantFindsItsRefunds() {
        val list = linkEntries(listOf(e(TxnType.DEBIT, 500.0, 0, "Flipkart"), e(TxnType.CREDIT, 500.0, 3, refund = true)))
        val state = UiState(
            entries = list,
            tags = mapOf("HDFCBK" to "c"),
            categories = listOf(dev.parsely.app.data.Category("c", "Cards")),
        )
        assertEquals(2, state.search("flipkart").size)
    }
}

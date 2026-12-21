package dev.parsely.app.parse

import org.junit.Assert.assertEquals
import org.junit.Test

class RefundsTest {
    private val day = 24 * 60 * 60 * 1000L
    private fun debit(id: Long, d: Long, amount: Double, merchant: String? = null, account: String? = "XX1", sender: String = "HDFCBK") =
        RefundCandidate(id, sender, d * day, TxnType.DEBIT, amount, "INR", account, merchant, refund = false)
    private fun refund(id: Long, d: Long, amount: Double, merchant: String? = null, account: String? = "XX1", sender: String = "HDFCBK") =
        RefundCandidate(id, sender, d * day, TxnType.CREDIT, amount, "INR", account, merchant, refund = true)

    @Test fun equalAmountOnTheSameCard() {
        assertEquals(mapOf(2L to 1L), Refunds.match(listOf(debit(1, 0, 799.0), refund(2, 5, 799.0))))
    }

    @Test fun onlyRefundCreditsAreMatched() {
        val plain = RefundCandidate(2, "HDFCBK", 5 * day, TxnType.CREDIT, 799.0, "INR", "XX1", null, refund = false)
        assertEquals(emptyMap<Long, Long>(), Refunds.match(listOf(debit(1, 0, 799.0), plain)))
    }

    @Test fun partialRefundsOfOneMerchantShareAPurchaseUpToItsAmount() {
        val m = Refunds.match(
            listOf(
                debit(1, 0, 1000.0, "flipkart"),
                refund(2, 3, 400.0, "flipkart"),
                refund(3, 4, 500.0, "flipkart"),
                refund(4, 5, 200.0, "flipkart"), // would go over 1000
            ),
        )
        assertEquals(mapOf(2L to 1L, 3L to 1L), m)
    }

    @Test fun partOfAPurchaseNeedsTheSameMerchant() {
        val items = listOf(debit(1, 0, 1000.0, "flipkart"), refund(2, 3, 400.0, "amazon"), refund(3, 3, 400.0))
        assertEquals(emptyMap<Long, Long>(), Refunds.match(items))
    }

    @Test fun genericMerchantsDoNotTieAPartialRefund() {
        assertEquals(emptyMap<Long, Long>(), Refunds.match(listOf(debit(1, 0, 1000.0, "payment"), refund(2, 3, 400.0, "payment"))))
    }

    @Test fun equalAmountWinsOverAPartOfTheSameMerchant() {
        val m = Refunds.match(
            listOf(debit(1, 1, 2000.0, "flipkart"), debit(2, 0, 500.0, "zomato"), refund(3, 3, 500.0, "flipkart")),
        )
        assertEquals(mapOf(3L to 2L), m)
    }

    @Test fun amongEqualAmountsTheSameMerchantThenTheClosest() {
        val m = Refunds.match(
            listOf(debit(1, 0, 500.0, "flipkart"), debit(2, 4, 500.0, "zomato"), debit(3, 5, 500.0), refund(4, 6, 500.0, "flipkart internet")),
            sameMerchant = { a, b -> a.startsWith(b) || b.startsWith(a) },
        )
        assertEquals(mapOf(4L to 1L), m)
        assertEquals(mapOf(5L to 3L), Refunds.match(listOf(debit(1, 0, 500.0), debit(3, 5, 500.0), refund(5, 6, 500.0))))
    }

    @Test fun windowCardSenderAndCurrency() {
        val items = listOf(
            debit(1, 0, 500.0),
            refund(2, 61, 500.0), // too late
            refund(3, 10, 500.0, account = "XX2"), // another card
            refund(4, 10, 500.0, sender = "ICICIB"), // another sender
            RefundCandidate(5, "HDFCBK", 10 * day, TxnType.CREDIT, 500.0, "USD", "XX1", null, refund = true),
            debit(6, 20, 300.0),
            refund(7, 19, 300.0), // before its purchase
        )
        assertEquals(emptyMap<Long, Long>(), Refunds.match(items))
    }

    @Test fun aRefundWithoutACardLooksAtTheSendersPurchases() {
        assertEquals(mapOf(2L to 1L), Refunds.match(listOf(debit(1, 0, 500.0, account = "XX9"), refund(2, 3, 500.0, account = null))))
    }

    @Test fun eachEqualPurchaseIsRefundedOnce() {
        val m = Refunds.match(listOf(debit(1, 0, 500.0), refund(2, 3, 500.0), refund(3, 4, 500.0)))
        assertEquals(mapOf(2L to 1L), m)
    }
}

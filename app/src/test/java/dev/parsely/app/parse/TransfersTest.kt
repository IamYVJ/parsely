package dev.parsely.app.parse

import org.junit.Assert.assertEquals
import org.junit.Test

class TransfersTest {
    private val hour = 60 * 60 * 1000L
    private fun c(id: Long, h: Long, type: TxnType, amount: Double, account: String?, currency: String = "INR") =
        TransferCandidate(id, h * hour, type, amount, currency, account)

    @Test fun cardBillPaidFromSavingsPairs() {
        val pairs = Transfers.pair(
            listOf(c(1, 0, TxnType.DEBIT, 5000.0, "HDFC|XX1111"), c(2, 3, TxnType.CREDIT, 5000.0, "HDFC|XX2222")),
        )
        assertEquals(mapOf(1L to 2L, 2L to 1L), pairs)
    }

    @Test fun aCardPaymentNamingNoCardPairsAcrossBanks() {
        val debit = c(1, 0, TxnType.DEBIT, 12000.0, "XX1").copy(bank = "HDFC")
        val paid = c(2, 1, TxnType.CREDIT, 12000.0, null).copy(bank = "INDUSIND", cardPayment = true)
        assertEquals(mapOf(1L to 2L, 2L to 1L), Transfers.pair(listOf(debit, paid)))
        // Any other credit without an account says too little.
        assertEquals(emptyMap<Long, Long>(), Transfers.pair(listOf(debit, paid.copy(cardPayment = false))))
    }

    @Test fun atOneBankTheDebitMustSayItPaysACard() {
        // A 12,000 purchase on the card, then a payment of 12,000 to it: the purchase is still spending.
        val purchase = c(1, 0, TxnType.DEBIT, 12000.0, "XX7").copy(bank = "HDFC")
        val paid = c(2, 5, TxnType.CREDIT, 12000.0, null).copy(bank = "HDFC", cardPayment = true)
        assertEquals(emptyMap<Long, Long>(), Transfers.pair(listOf(purchase, paid)))
        val savings = c(3, 4, TxnType.DEBIT, 12000.0, "XX1").copy(bank = "HDFC", cardPayment = true)
        assertEquals(mapOf(2L to 3L, 3L to 2L), Transfers.pair(listOf(purchase, paid, savings)))
    }

    @Test fun refundOnTheSameCardDoesNotPair() {
        val pairs = Transfers.pair(
            listOf(c(1, 0, TxnType.DEBIT, 500.0, "XX1"), c(2, 5, TxnType.CREDIT, 500.0, "XX1")),
        )
        assertEquals(emptyMap<Long, Long>(), pairs)
    }

    @Test fun twoEqualPaymentsDoNotPair() {
        val pairs = Transfers.pair(
            listOf(c(1, 0, TxnType.DEBIT, 500.0, "XX1"), c(2, 1, TxnType.DEBIT, 500.0, "XX2")),
        )
        assertEquals(emptyMap<Long, Long>(), pairs)
    }

    @Test fun needsSameAmountCurrencyAndWindow() {
        val pairs = Transfers.pair(
            listOf(
                c(1, 0, TxnType.DEBIT, 500.0, "XX1"),
                c(2, 1, TxnType.CREDIT, 500.5, "XX2"),
                c(3, 1, TxnType.CREDIT, 500.0, "XX2", currency = "USD"),
                c(4, 49, TxnType.CREDIT, 500.0, "XX2"),
                c(5, 1, TxnType.CREDIT, 500.0, null),
            ),
        )
        assertEquals(emptyMap<Long, Long>(), pairs)
    }

    @Test fun eachTransactionPairsOnceWithTheClosest() {
        val pairs = Transfers.pair(
            listOf(
                c(1, 0, TxnType.DEBIT, 100.0, "XX1"),
                c(2, 10, TxnType.DEBIT, 100.0, "XX1"),
                c(3, 9, TxnType.CREDIT, 100.0, "XX2"),
            ),
        )
        // The credit goes to the debit an hour away, not the one nine hours away.
        assertEquals(mapOf(2L to 3L, 3L to 2L), pairs)
    }
}

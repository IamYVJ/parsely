package dev.parsely.app.model

import dev.parsely.app.data.Category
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

    @Test fun aTransferBetweenOwnAccountsAtOneBankIsNotSpending() {
        val t = linkEntries(
            listOf(
                e("AD-HDFCBK-S", 0, "UPDATE: INR 2,500.50 debited from HDFC Bank XX1234 on 20-DEC-26. Info: IB FUNDS TRANSFER DR-XXXXXXXXXX9876-ASHA VERMA. Avl bal:INR 20,000.00"),
                e("AD-HDFCBK-S", 0, "Update! INR 2,500.50 deposited in HDFC Bank A/c XX9876 on 20-DEC-26 for IB FUNDS TRANSFER CR-XXXXXXXXXX1234-ASHA VERMA.Avl bal INR 70,000.00."),
            ),
        ).totals()
        assertEquals(emptyMap<String, Double>(), t.spent)
        assertEquals(emptyMap<String, Double>(), t.received)
        assertEquals(mapOf("INR" to 2500.5), t.moved)
    }

    @Test fun twoAlertsWithTheNumberInTheNarrationCountOnce() {
        val list = linkEntries(
            listOf(
                e("AD-HDFCBK-S", 0, "HDFC Bank: Rs 1500.00 debited from a/c **1234 on 14-12-26 to VPA shop@icici(UPI Ref No 434512345678). Not you? Call on 18002586161 to report"),
                e("AD-HDFCBK-S", 0, "UPDATE: INR 1,500.00 debited from HDFC Bank XX1234 on 14-DEC-26. Info: UPI-Corner.Shop-shop@icici-ICIC0000001-434512345678-payment on APP. Avl bal:INR 9,000.00"),
            ),
        )
        assertEquals(mapOf("INR" to 1500.0), list.withoutRepeats().totals().spent)
    }

    private fun numbered(hours: Long, ref: String) = e("AD-KOTAKB", hours, "INR 640 spent on Kotak Bank Card x1234 on 31-DEC-2026 at UPI-$ref-CHAIP. Avl limit INR 23977.")
    private fun plain(hours: Long, to: String = "chaipoint@icici") = e("AD-KOTAKB", hours, "Rs.640.00 is spent on your Kotak credit card XXXX1234 to $to on 31-12-26.")

    @Test fun aPlainAlertBesideANumberedOneCountsOnce() {
        fun spent(vararg list: Entry) = linkEntries(list.toList()).withoutRepeats().totals().spent["INR"]
        assertEquals(640.0, spent(numbered(0, "434512345678"), plain(0))!!, 0.001)
        // Two real payments, each with both alerts.
        assertEquals(1280.0, spent(numbered(0, "434512345678"), plain(0), numbered(0, "434512345679"), plain(0))!!, 0.001)
        // Another payee, or another time, is another payment.
        assertEquals(1280.0, spent(numbered(0, "434512345678"), plain(0, "bookshop@icici"))!!, 0.001)
        assertEquals(1280.0, spent(numbered(0, "434512345678"), plain(1))!!, 0.001)
        assertEquals(1280.0, spent(plain(0), plain(0))!!, 0.001)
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

    private fun sent(to: String, ref: String) =
        e("AD-HDFCBK-S", 0, "Sent Rs.500.00 From HDFC Bank A/C *1234 To $to On 04/12/26 Ref $ref")

    private fun got(from: String, ref: String) =
        e("AD-KOTAKB-S", 20, "Received Rs.500.00 in your Kotak Bank AC X5678 from $from on 05-12-26.UPI Ref:$ref.")

    @Test fun aShopAndAFriendAreNotATransfer() {
        // By their UPI numbers, and by their names when one gives no number.
        for (list in listOf(
            listOf(sent("BLINKIT", "433912345678"), got("ravi@okaxis", "434012345678")),
            listOf(sent("BLINKIT", "1"), got("ravi@okaxis", "434012345678")),
        )) {
            val t = linkEntries(list).totals()
            assertEquals(mapOf("INR" to 500.0), t.spent)
            assertEquals(mapOf("INR" to 500.0), t.received)
            assertEquals(emptyMap<String, Double>(), t.moved)
        }
    }

    @Test fun moneySentToOneselfStillPairs() {
        for (list in listOf(
            // One UPI number, whatever the names.
            listOf(sent("asha@okaxis", "433912345678"), got("averma99@okhdfcbank", "433912345678")),
            // One's own name on both sides.
            listOf(sent("ASHA VERMA", "1"), got("ashaverma@okhdfcbank", "433912345678")),
            listOf(sent("Asha Verma", "1"), got("ASHA V", "433912345678")),
            // The other side names only a bank, or nobody.
            listOf(sent("ASHA VERMA", "1"), e("AD-KOTAKB-S", 1, "Rs.500.00 credited to your Kotak Bank AC X5678 on 05-12-26 from HDFC Bank")),
            listOf(sent("ASHA VERMA", "1"), e("AD-KOTAKB-S", 1, "Rs.500.00 credited to your Kotak Bank AC X5678 on 05-12-26")),
        )) {
            assertEquals(list[1].sms.body, mapOf("INR" to 500.0), linkEntries(list).totals().moved)
        }
    }

    @Test fun aRefundFromTheBanksOtherSenderIdIsMatched() {
        val spent = e("AD-ICICIB-S", 0, "INR 799.00 spent using ICICI Bank Card XX1234 on 01-Dec-26 on FLIPKART.")
        val back = e("AD-ICICIT-S", 90, "Refund of Rs 799.00 from FLIPKART has been credited to your card ending 1234.")
        val t = linkEntries(listOf(spent, back)).totals()
        assertEquals(mapOf("INR" to 0.0), t.spent)
        assertEquals(emptyMap<String, Double>(), t.received)
        // Another bank's card with the same last digits is another card.
        val other = e("AD-HDFCBK-S", 90, "Refund of Rs 799.00 from FLIPKART has been credited to your card ending 1234.")
        assertEquals(mapOf("INR" to 799.0), linkEntries(listOf(spent, other)).totals().received)
    }

    private fun state(list: List<Entry>, tags: Map<String, String>) =
        UiState(entries = linkEntries(list), tags = tags, categories = listOf(Category("c", "ICICI"), Category("w", "Wallet")))

    private val alert = "ICICI Bank Acct XX123 debited for Rs 300.00 on 05-Dec-26; PRIYA S credited. UPI:434512349876."

    @Test fun twoMessagesAboutOnePaymentCountOnce() {
        val s = state(
            listOf(
                e("AD-ICICIB-S", 1, alert),
                e("AD-ICICIT-S", 0, "Rs 300.00 debited from ICICI Bank Acct XX123 on 05-Dec-26 to PRIYA S. UPI Ref 434512349876."),
            ),
            mapOf("ICICIB" to "c", "ICICIT" to "c"),
        )
        val list = s.entriesFor("c")
        assertEquals(mapOf("INR" to 300.0), list.totals().spent)
        assertEquals(1, list.totals().count)
        assertEquals(2, list.size) // the other is still there, as a message
        assertEquals(300.0, list.topMerchants().single().amount, 0.001)
        assertEquals(300.0, s.spendingByLabel(s.categorised()).single().amount, 0.001)
        assertEquals(1, s.search("priya").size)
        assertEquals(2, s.toCsv(list).trim().lines().size) // the header and one payment
    }

    @Test fun aRepeatStillCountsWhereItsTwinIsNotShown() {
        val list = listOf(
            e("AD-ICICIB-S", 1, alert),
            e("AD-IPAYTM-S", 0, "Paid Rs.300 to PRIYA S via UPI. UPI Ref 434512349876"),
        )
        val both = state(list, mapOf("ICICIB" to "c", "IPAYTM" to "w"))
        for (id in listOf("c", "w")) assertEquals(mapOf("INR" to 300.0), both.entriesFor(id).totals().spent)
        assertEquals(mapOf("INR" to 300.0), both.entriesFor(setOf("c", "w")).totals().spent)
        val walletOnly = state(list, mapOf("IPAYTM" to "w"))
        assertEquals(mapOf("INR" to 300.0), walletOnly.categorised().totals().spent)
    }

    @Test fun differentPaymentsAreNotRepeats() {
        val s = state(
            listOf(
                e("AD-ICICIB-S", 0, alert),
                e("AD-ICICIB-S", 1, alert.replace("434512349876", "434512349877")), // the same again
                e("AD-ICICIB-S", 2, "ICICI Bank Acct XX123 debited for Rs 300.00 on 05-Dec-26; PRIYA S credited."), // no number
                e("AD-ICICIB-S", 3, "Rs 300.00 credited to ICICI Bank Acct XX123 on 05-Dec-26 from PRIYA S. UPI Ref 434512349876."), // came back
            ),
            mapOf("ICICIB" to "c"),
        )
        val t = s.entriesFor("c").totals()
        assertEquals(mapOf("INR" to 900.0), t.spent)
        assertEquals(mapOf("INR" to 300.0), t.received)
    }

    @Test fun aTransferReportedTwiceIsStillATransfer() {
        val s = state(
            listOf(
                e("AD-ICICIB-S", 0, "ICICI Bank Acct XX123 debited for Rs 300.00 on 05-Dec-26; ASHA V credited. UPI:434512349876."),
                e("AD-ICICIT-S", 0, "Rs 300.00 debited from ICICI Bank Acct XX123 on 05-Dec-26 via UPI. UPI Ref 434512349876."),
                e("AD-KOTAKB-S", 1, "Received Rs.300.00 in your Kotak Bank AC X5678 from asha@okicici on 05-12-26.UPI Ref:434512349876."),
            ),
            mapOf("ICICIT" to "c", "KOTAKB" to "c"), // the fuller of the two debits isn't tagged
        )
        val t = s.entriesFor("c").totals()
        assertEquals(mapOf("INR" to 300.0), t.moved)
        assertEquals(emptyMap<String, Double>(), t.spent)
        assertEquals(emptyMap<String, Double>(), t.received)
    }
}

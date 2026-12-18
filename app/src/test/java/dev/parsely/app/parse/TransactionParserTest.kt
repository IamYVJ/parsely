package dev.parsely.app.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransactionParserTest {

    private fun p(s: String) = TransactionParser.parse(s)

    @Test fun hsbcCardSpend() {
        val t = p("Thank you for using HSBC Credit Card ending 1234 for INR 1,250.50 at AMAZON PAY INDIA on 18-12-2026 at 14:22. Your available limit is INR 98,749.50.")!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(1250.50, t.amount, 0.001)
        assertEquals("INR", t.currency)
        assertEquals("AMAZON PAY INDIA", t.counterparty)
        assertEquals("XX1234", t.account)
        assertEquals(98749.50, t.balance!!, 0.001)
    }

    @Test fun cardSpendRsFormat() {
        val t = p("Rs.499.00 spent on your SBI Credit Card ending 5678 at SWIGGY on 12/12/26. Avl Lmt Rs.45,000.00")!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(499.0, t.amount, 0.001)
        assertEquals("SWIGGY", t.counterparty)
        assertEquals("XX5678", t.account)
        assertEquals(45000.0, t.balance!!, 0.001)
    }

    @Test fun cardPaymentReceivedIsCredit() {
        val t = p("Dear Cardmember, payment of INR 15,000.00 has been received towards your HSBC Credit Card ending 1234 on 15DEC26. Thank you.")!!
        assertEquals(TxnType.CREDIT, t.type)
        assertEquals(15000.0, t.amount, 0.001)
    }

    @Test fun accountCredited() {
        val t = p("Your A/c XX9012 is credited with INR 52,000.00 on 01-12-2026 by NEFT from ACME TECHNOLOGIES PVT LTD. Avl Bal INR 1,02,345.67")!!
        assertEquals(TxnType.CREDIT, t.type)
        assertEquals(52000.0, t.amount, 0.001)
        assertEquals("XX9012", t.account)
        assertEquals("ACME TECHNOLOGIES PVT LTD", t.counterparty)
        assertEquals(102345.67, t.balance!!, 0.001)
    }

    @Test fun upiDebitToVpa() {
        val t = p("Rs.250.00 debited from A/c XX3456 on 17-12-26 to VPA zomato@icici (UPI Ref No 434512345678). Not you? Call 18002586161")!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(250.0, t.amount, 0.001)
        assertEquals("zomato@icici", t.counterparty)
        assertEquals("XX3456", t.account)
    }

    @Test fun hdfcSentUpi() {
        val t = p("Sent Rs.120.00\nFrom HDFC Bank A/C *7788\nTo RAHUL KUMAR\nOn 16/12/26\nRef 434567890123\nNot You?\nCall 18002586161/SMS BLOCK UPI to 7308080808")!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(120.0, t.amount, 0.001)
        assertEquals("RAHUL KUMAR", t.counterparty)
        assertEquals("XX7788", t.account)
    }

    @Test fun icicDebitWithSemicolonName() {
        val t = p("ICICI Bank Acct XX111 debited for Rs 300.00 on 14-Dec-26; PRIYA S credited. UPI:434512349876. Call 18002662 for dispute.")!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(300.0, t.amount, 0.001)
        assertEquals("PRIYA S", t.counterparty)
    }

    @Test fun atmWithdrawal() {
        val t = p("INR 2,000.00 withdrawn at ATM MG ROAD BANGALORE from A/c XX4321 on 10-12-26. Avl bal INR 8,000.00")!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(2000.0, t.amount, 0.001)
        assertEquals("ATM MG ROAD BANGALORE", t.counterparty)
    }

    @Test fun refundIsCredit() {
        val t = p("Refund of Rs 799.00 from FLIPKART has been credited to your card ending 1234.")!!
        assertEquals(TxnType.CREDIT, t.type)
        assertEquals(799.0, t.amount, 0.001)
        assertEquals("FLIPKART", t.counterparty)
    }

    @Test fun otpIgnored() {
        assertNull(p("123456 is your OTP for a transaction of INR 1,250.50 at AMAZON on HSBC card ending 1234. Do not share."))
    }

    @Test fun dueReminderIgnored() {
        assertNull(p("Your HSBC Credit Card statement: Total amount due INR 12,345.00, minimum amount due INR 620.00. Due date 05-01-27."))
    }

    @Test fun promoIgnored() {
        assertNull(p("Congratulations! You have a pre-approved loan of upto Rs 5,00,000. Apply now."))
    }

    @Test fun declinedIgnored() {
        assertNull(p("Your transaction of INR 5,000 at XYZ STORE on HSBC card ending 1234 was declined due to insufficient limit."))
    }

    @Test fun noAmountIgnored() {
        assertNull(p("Your card ending 1234 has been dispatched."))
    }

    @Test fun senderKeys() {
        assertEquals("HSBCIN", SenderKey.of("AD-HSBCIN"))
        assertEquals("HSBCIN", SenderKey.of("VM-HSBCIN-S"))
        assertEquals("HSBCIN", SenderKey.of("HSBCIN"))
        assertEquals("9876543210", SenderKey.of("+91 98765 43210"))
        assertEquals("9876543210", SenderKey.of("09876543210"))
    }
}

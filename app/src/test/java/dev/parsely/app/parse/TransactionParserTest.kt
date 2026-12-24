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
        assertEquals(true, t.refund)
    }

    @Test fun reversalIsRefund() {
        val t = p("Your txn of Rs 450.00 on card XX1234 has been reversed and credited to your card.")!!
        assertEquals(TxnType.CREDIT, t.type)
        assertEquals(true, t.refund)
    }

    @Test fun reversedCashbackIsNotARefund() {
        assertEquals(false, p("Cashback of Rs 100 on your card XX1234 has been reversed and debited.")!!.refund)
    }

    @Test fun refundNoticeIsNotARefundYet() {
        val t = p("Refund of Rs 799.00 initiated by FLIPKART. It will be credited to your card ending 1234 in 5-7 days.")
        assertEquals(false, t?.refund ?: false)
    }

    @Test fun cashbackAndPurchasesAreNotRefunds() {
        assertEquals(false, p("Cashback of INR 150 has been credited to your Axis Bank Credit Card XX5678")!!.refund)
        assertEquals(false, p("Thank you for using HSBC Credit Card ending 1234 for INR 500 at AMAZON on 18-12-2026")!!.refund)
    }

    // Formats below were found by running the parser over real (masked) bank SMS.
    // All values here are made up.

    @Test fun axisDebitUpiPath() {
        val t = p("Debit INR 1500.00 Axis Bank A/c XX4455 12-12-26 10:15:30 UPI/P2A/434512345678/Asha Verma Not you? SMS BLOCKUPI Cust ID to 919951860002")!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(1500.0, t.amount, 0.001)
        assertEquals("Asha Verma", t.counterparty)
        assertEquals("XX4455", t.account)
    }

    @Test fun axisSpentMerchantAfterTime() {
        val t = p("Spent INR 450 Axis Bank Card no. XX5678 12-12-26 20:01:02 IST BLUE TOKAI Avl Limit: INR 154000.50 Not you? SMS BLOCK 5678 to 919951860002")!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(450.0, t.amount, 0.001)
        assertEquals("BLUE TOKAI", t.counterparty)
        assertEquals(154000.50, t.balance!!, 0.001)
    }

    @Test fun axisSpentCardFirst() {
        val t = p("Spent Card no. XX5678 INR 89.50 12-12-26 08:30:00 Zepto Avl Lmt INR 154000.50 SMS BLOCK 5678 to 919951860002, if not you - Axis Bank")!!
        assertEquals(89.50, t.amount, 0.001)
        assertEquals("Zepto", t.counterparty)
        assertEquals("XX5678", t.account)
    }

    @Test fun iciciSpentOnDateOnMerchant() {
        val t = p("INR 640.00 spent using ICICI Bank Card XX2211 on 05-Sep-26 on SWIGGY LIMITED. Avl Limit: INR 2,10,000.00. If not you, call 1800 2662/SMS BLOCK 2211 to 9215676766.")!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals("SWIGGY LIMITED", t.counterparty)
        assertEquals(210000.0, t.balance!!, 0.001)
    }

    @Test fun bobCreditFromColon() {
        val t = p("Rs.250 Credited to A/c ...6789 from:NITIN RAO. Total Bal:Rs.10500.00CR. Avlbl Amt:Rs.10500.00(12-12-2026 09:00:00) - Bank of Baroda")!!
        assertEquals(TxnType.CREDIT, t.type)
        assertEquals(250.0, t.amount, 0.001)
        assertEquals("NITIN RAO", t.counterparty)
        assertEquals("XX6789", t.account)
    }

    @Test fun axisCreditInfoNeft() {
        val t = p("INR 75000.00 credited to A/c no. XX4455 on 01-12-26 at 10:00:00 IST. Info - NEFT-CITIN26123456-GLOBEX CORP. Chk Bal https://example.in/x - Axis Bank")!!
        assertEquals(TxnType.CREDIT, t.type)
        assertEquals("GLOBEX CORP", t.counterparty)
    }

    @Test fun phoneNumberVpaIsAName() {
        val t = p("Credit Alert! Rs.900.00 credited to HDFC Bank A/c XX7788 on 10-12-26 from VPA 9800011122@ybl (UPI 434500001111)")!!
        assertEquals(TxnType.CREDIT, t.type)
        assertEquals("9800011122@ybl", t.counterparty)
    }

    @Test fun hdfcMoneyTransfer() {
        val t = p("Money Transfer:Rs 2500.00 from HDFC Bank A/c **7788 on 10-12-26 to Kiran Das UPI: 434500002222 Not you? Call 18002586161")!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(2500.0, t.amount, 0.001)
        assertEquals("Kiran Das", t.counterparty)
        assertEquals("XX7788", t.account)
    }

    @Test fun moneyTransferReceivedIsCredit() {
        val t = p("Money Transfer: Rs. 1500 money credited on 10.12.26 by Kiran Das. Check here: https://example.in/x")!!
        assertEquals(TxnType.CREDIT, t.type)
        assertEquals("Kiran Das", t.counterparty)
    }

    @Test fun titleBeforeNameIsSkipped() {
        val t = p("Sent Rs.300.00 From HDFC Bank A/C *7788 To Mr. Vikram Shah . On 10/12/26 Ref 434500003333 Not You? Call 18002586161")!!
        assertEquals("Vikram Shah", t.counterparty)
    }

    @Test fun ownBankIsNotAPayee() {
        val t = p("INR 1200.00 debited to HDFC Bank A/C No XXXXXXXX7788 towards Bright Future School / 9800011122 with UMRN HDFC0000000000001111")!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals("Bright Future School / 9800011122", t.counterparty)
    }

    @Test fun merchantWithNumberInName() {
        val t = p("Spent Rs.180 On HDFC Bank Card 7788 At Cafe 24 Seven On 2026-12-10:18:20:11.Not You? To Block+Reissue Call 18002586161")!!
        assertEquals("Cafe 24 Seven", t.counterparty)
    }

    @Test fun cardBillPaymentIsCredit() {
        val t = p("Dear Customer, thank you for your Payment of INR 5,000.00 towards your IndusInd Bank Credit Card on 10/12/2026 - IndusInd Bank")!!
        assertEquals(TxnType.CREDIT, t.type)
        assertNull(t.counterparty)
        val h = p("HSBC Credit Card payment of INR 12,000.00 processed successfully on 10-DEC-2026 for card ending with 1234. Thank you. For help, call 18002673456.")!!
        assertEquals(TxnType.CREDIT, h.type)
        assertNull(h.counterparty)
    }

    @Test fun cashbackWithCongratulationsIsCredit() {
        val t = p("Congratulations! Cashback of INR 150 has been credited to your Axis Bank Credit Card XX5678 towards your recent spends - Axis Bank")!!
        assertEquals(TxnType.CREDIT, t.type)
        assertEquals(150.0, t.amount, 0.001)
    }

    @Test fun doctorIsNotADebit() {
        assertNull(p("Dear Asha, your appointment with Dr Mehta is confirmed for 12 Dec. Please pay Rs 800 at the counter."))
    }

    @Test fun drCrNextToAmountStillCount() {
        assertEquals(TxnType.DEBIT, p("A/c XX1234: INR 500.00 Dr on 10-12-26 for ATM WDL. Bal INR 1,000.00")!!.type)
        assertEquals(TxnType.CREDIT, p("A/c XX1234: INR 500.00 Cr on 10-12-26 by NEFT. Bal INR 1,500.00")!!.type)
    }

    @Test fun sipUnitsAreNotAPayee() {
        val t = p("Your SIP Purchase in Folio 12345678/90 under Sample Flexi Cap Fund-Direct for Rs. 500.00 has been processed at the NAV of 101.25 for 4.938 units on 05-Dec-2026.")!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(500.0, t.amount, 0.001)
        assertEquals(null, t.counterparty?.takeIf { it.first().isDigit() })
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

    @Test fun adviceAboutOtpsDoesNotHideAPayment() {
        for (advice in listOf(
            "Never share your OTP, PIN or CVV with anyone.",
            "Do not share OTP with anyone.",
            "Bank never asks for OTP.",
            "OTP/PIN should never be shared.",
            "Beware: sharing your OTP can lead to fraud.",
        )) {
            val t = p("Rs 2,000 debited from A/c XX1234 on 05-Dec-26 at ATM. $advice")
            assertEquals(advice, 2000.0, t!!.amount, 0.001)
            assertEquals(TxnType.DEBIT, t.type)
        }
    }

    @Test fun realOtpsAreStillSkipped() {
        assertNull(p("123456 is OTP for txn of Rs.500 at AMAZON on card XX1234, do not share it with anyone"))
        assertNull(p("OTP for purchase of Rs 500 at AMAZON on card XX1234 is 123456. Never share your OTP with anyone."))
        assertNull(p("Use 123456 as your One Time Password for payment of Rs 500 from A/c XX1234. Bank never calls for OTP."))
        assertNull(p("OTP is 1234 for txn of Rs 500 on card XX1234 and should not be shared"))
        assertNull(p("If you are making a txn of Rs 500 on card XX1234, OTP is 123456"))
    }

    @Test fun aFailureThatMightHaveBeenDoesNotHideAPayment() {
        val t = p("Rs.500.00 debited from a/c XX1234 on 05-12-26 to VPA shop@ybl. Not you? Call 18002586161 if transaction failed")!!
        assertEquals(500.0, t.amount, 0.001)
        assertEquals("shop@ybl", t.counterparty)
    }

    @Test fun failedPaymentsAreStillSkipped() {
        assertNull(p("Your UPI payment of Rs 500 from A/c XX1234 failed. If not done by you, call 18002586161"))
        assertNull(p("Txn of Rs 500 on card XX1234 was unsuccessful. If debited, it will be reversed in 3 days."))
        assertNull(p("Your txn of Rs 500 on card XX1234 failed. Any amount debited will be credited back in 3 days."))
        assertNull(p("If your txn of Rs 500 on card XX1234 has failed, the amount will be refunded."))
    }

    @Test fun aFailedPaymentGivenBackIsARefund() {
        val t = p("Dear Customer, Rs 450.00 debited from A/c XX123 on 05-Dec-26 for a failed UPI txn has been reversed and credited.")!!
        assertEquals(TxnType.CREDIT, t.type)
        assertEquals(true, t.refund)
    }

    @Test fun aDueDateDoesNotHideAPaymentMade() {
        assertEquals(TxnType.DEBIT, p("Rs 1,299 debited from A/c XX1234 for Airtel bill due on 05-12-26. Avl Bal Rs 9000")!!.type)
        assertEquals(12500.0, p("EMI of Rs 12,500.00 due on 05-12-26 for loan 1234 has been debited from your A/c XX5678.")!!.amount, 0.001)
        val paid = p("Payment of Rs 5,000 received on your credit card XX1234. Total due now Rs 0.")!!
        assertEquals(TxnType.CREDIT, paid.type)
        assertEquals(5000.0, paid.amount, 0.001)
    }

    @Test fun billsAreStillSkipped() {
        assertNull(p("Payment of Rs 5,000 for card XX1234 is due on 05-01-27. Ignore if already debited from your A/c."))
        assertNull(p("Total amount due on card XX1234 is Rs 5,000, due date 05-01-27. It will be debited from A/c XX5678."))
    }

    @Test fun aWordOnTheNextPaymentDoesNotHideThisOne() {
        val t = p("Rs. 649 deducted for NETFLIX mandate on HDFC Bank Credit Card xx1234. Next payment will be charged on 05-01-27.")!!
        assertEquals(649.0, t.amount, 0.001)
        assertNull(p("Rs 649 will be debited on 05-01-27 from card XX1234. Last month Rs 649 was debited from your card."))
    }

    @Test fun sbiUpiNamesNoCurrency() {
        val t = p("Dear UPI user A/C X1234 debited by 250.0 on date 05Dec26 trf to RAMESH KUMAR Refno 434512345678. If not u? call 1800111109. -SBI")!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(250.0, t.amount, 0.001)
        assertEquals("INR", t.currency)
        assertEquals("RAMESH KUMAR", t.counterparty)
        assertEquals("XX1234", t.account)
        assertEquals(TxnType.CREDIT, p("Dear UPI user A/C X1234 credited by 1,250.50 on date 05Dec26 by RAMESH KUMAR Refno 434512345678 -SBI")!!.type)
    }

    @Test fun aNumberThatIsNotMoneyIsNotAnAmount() {
        assertNull(p("Your card XX1234 has been credited with 500 reward points."))
        assertNull(p("Your card XX1234 has been credited with 500 bonus points on 05-12-26."))
        assertNull(p("A/c XX1234 debited for 2 transactions. Call 18002586161 for details."))
        assertNull(p("Your request was credited by 05-12-26."))
    }

    @Test fun punctuationBetweenCurrencyAndAmount() {
        for (a in listOf("Rs:90.00", "Rs.:90", "INR. 90", "INR: 90", "Rs. 90", "Rs.90", "₹90")) {
            assertEquals(a, 90.0, p("A/c *1234 Debited for $a on 05-12-2026 10:00:00 by Mob Bk Avl Bal Rs:2500.00")!!.amount, 0.001)
        }
        assertEquals(2500.0, p("A/c *1234 Debited for Rs:90.00 on 05-12-2026 10:00:00 by Mob Bk Avl Bal Rs:2500.00")!!.balance!!, 0.001)
    }

    @Test fun moneySentIsNotReceived() {
        val neft = TransactionParser.parse(
            "HSBC: Dear HSBC Customer, your NEFT transaction with reference number HSBCN12345678901 for INR 5,000.00 " +
                "has been credited to the HDFC A/c XXXXXXXXXX1234 of RAVI KUMAR on 01-12-2026 at 10:00:00 .",
            "HSBCIN",
        )!!
        assertEquals(TxnType.DEBIT, neft.type)
        assertEquals("RAVI KUMAR", neft.counterparty)
        val imps = p("Dear Customer, Rs 5,000.00 has been credited to beneficiary RAVI KUMAR from your A/c XX123 via IMPS.")!!
        assertEquals(TxnType.DEBIT, imps.type)
        assertEquals("RAVI KUMAR", imps.counterparty)
        assertEquals("XX123", imps.account)
    }

    @Test fun moneyReceivedStaysReceived() {
        fun type(body: String, sender: String) = TransactionParser.parse(body, sender)!!.type
        assertEquals(TxnType.CREDIT, type("Rs 5,000 credited to HDFC Bank A/c XX1234 on 05-12-26 from VPA ravi@okicici", "HDFCBK"))
        assertEquals(TxnType.CREDIT, type("Rs 5,000 credited to your A/c XX1234 by IMPS from ICICI Bank A/c XX9999 of RAVI", "HDFCBK"))
        assertEquals(TxnType.CREDIT, type("Rs 500 has been credited to your Axis Bank account XX1234", "IPAYTM"))
        assertEquals(TxnType.CREDIT, type("Refund of Rs 500 from FLIPKART has been credited to your card ending 1234.", "HSBCIN"))
    }

    @Test fun aCardBillPaidFromAnAccountIsADebitThere() {
        for (body in listOf(
            "Your payment of Rs 12,000.00 from HDFC Bank A/c XX1234 towards your HSBC Credit Card XX9999 is successful.",
            "Rs.12000.00 paid from HDFC Bank A/c XX1234 towards your HSBC Credit Card XX9999 payment processed.",
        )) {
            val t = TransactionParser.parse(body, "HDFCBK")!!
            assertEquals(body, TxnType.DEBIT, t.type)
            assertEquals("XX1234", t.account)
        }
        // The card's own message is still money coming in.
        assertEquals(TxnType.CREDIT, p("Payment of Rs 12,000 from your account has been received towards your HSBC Credit Card XX9999.")!!.type)
    }

    @Test fun offersAreNotTransactions() {
        for (body in listOf(
            "Convert your purchase of Rs 20,000.00 at CROMA on HDFC Bank Credit Card XX1234 into easy EMIs. Click https://example.in",
            "Get 10% cashback up to Rs 500 on dining with your HDFC Bank Credit Card XX1234. T&C",
            "Get Rs 500 cashback on purchase of Rs 2000 at BIG SALE. Shop now",
            "Enjoy flat Rs 200 off on a purchase of Rs 999 with card XX1234.",
        )) assertNull(body, p(body))
    }

    @Test fun debitsStillToComeAreNotTransactions() {
        for (body in listOf(
            "Dear Customer, INR 649.00 will be auto-debited on 08-12-26 from your ICICI Bank Credit Card XX1234 towards NETFLIX.",
            "INR 649.00 will be automatically debited from your A/c XX1234 on 08-12-26 towards NETFLIX.",
            "Rs 649 for NETFLIX is scheduled to be debited from A/c XX1234 on 08-12-26 as per your mandate.",
            "You have set up a mandate for payment of Rs 5,000.00 to ZERODHA from A/c XX1234.",
            "UPI mandate of Rs 649 to NETFLIX successfully created. Payment of Rs 649 from A/c XX1234 every month.",
        )) assertNull(body, p(body))
    }

    @Test fun paymentsWithAnOfferOrMandateStillCount() {
        for ((body, amount) in listOf(
            "Rs.25,000 spent on HDFC Bank Card XX1234 at CROMA on 05-12-26. Convert to EMI: https://example.in" to 25000.0,
            "Thank you for using HSBC Credit Card ending 1234 for INR 500 at AMAZON on 18-12-2026. Get 5% cashback on your next spend." to 500.0,
            "Paid Rs.75 to Chai Point from Paytm Balance. Get Rs 10 cashback on your next payment." to 75.0,
            "Sent Rs.120.00 From HDFC Bank A/C *7788 To RAHUL KUMAR On 16/12/26. Earn rewards up to Rs 50" to 120.0,
            "Rs 649 debited from A/c XX1234 on 08-12-26 towards NETFLIX for the mandate registered by you." to 649.0,
            "PAYMENT ALERT! INR 2500.00 deducted from HDFC Bank A/C No 1234 towards LIC UMRN: HDFC7000000000" to 2500.0,
        )) {
            val t = p(body)
            assertEquals(body, amount, t?.amount ?: 0.0, 0.001)
            assertEquals(body, TxnType.DEBIT, t!!.type)
        }
    }

    @Test fun paymentNumbers() {
        fun ref(s: String) = p(s)!!.ref
        assertEquals("434512345678", ref("Rs.250.00 debited from A/c XX3456 on 17-12-26 to VPA zomato@icici (UPI Ref No 434512345678). Not you? Call 18002586161"))
        assertEquals("434512345678", ref("Debit INR 1500.00 Axis Bank A/c XX4455 12-12-26 10:15:30 UPI/P2A/434512345678/Asha Verma Not you? SMS BLOCKUPI Cust ID to 919951860002"))
        assertEquals("434512345678", ref("A/C X1234 debited by 250.0 on date 05Dec26 trf to RAMESH KUMAR Refno 434512345678"))
        assertEquals("CITIN26123456", ref("INR 75000.00 credited to A/c no. XX4455 on 01-12-26. Info - NEFT-CITIN26123456-GLOBEX CORP."))
        assertNull(ref("INR 1200.00 debited to HDFC Bank A/C No XX7788 towards Bright Future School with UMRN HDFC0000000000001111"))
        assertNull(ref("Rs 500 debited from A/c XX1234. SMS BLOCKUPI to 919951860002"))
    }

    @Test fun theLimitKeepsItsOwnCurrency() {
        val t = p("USD 20.00 spent using ICICI Bank Card XX1234 on 05-Dec-26 on OPENAI. Avl Limit: INR 2,00,000.00. If not you, call 1800 2662")!!
        assertEquals("USD", t.currency)
        assertEquals(200000.0, t.balance!!, 0.001)
        assertEquals("INR", t.balanceCurrency)
    }

    @Test fun otherCurrenciesAreRead() {
        val thb = p("Thank you for using HSBC Credit Card ending 1234 for THB 1,250.50 at 7 ELEVEN on 18-12-2026. Your available limit is INR 98,749.50.")!!
        assertEquals("THB", thb.currency)
        assertEquals(1250.50, thb.amount, 0.001)
        assertEquals("INR", thb.balanceCurrency)
        assertEquals("JPY", p("JPY 3,000.00 spent using ICICI Bank Card XX1234 on 05-Dec-26 on LAWSON. Avl Limit: INR 2,00,000.00.")!!.currency)
    }

    @Test fun wordsAreNotCurrencies() {
        assertNull(p("Your card XX1234 was used for a payment. To report fraud 18002586161"))
        assertNull(p("Card XX1234 used at SHOP. To report FRAUD 18002586161"))
    }

    @Test fun sbiSalaryIsACredit() {
        val t = TransactionParser.parse("Your A/C XXXXX561234 has credit for BY SALARY of Rs 50,000.00 on 01/12/26. Avl Bal Rs 60,000.00.-SBI", "SBIINB")!!
        assertEquals(TxnType.CREDIT, t.type)
        assertEquals(50000.0, t.amount, 0.001)
        assertEquals("SALARY", t.counterparty)
        assertEquals("XX1234", t.account)
        assertEquals(60000.0, t.balance!!, 0.001)
        assertEquals(false, t.refund)
    }

    @Test fun sbiAccountEntries() {
        fun check(body: String, type: TxnType, amount: Double, name: String?) {
            val t = p(body)
            assertEquals(body, type, t?.type)
            assertEquals(body, amount, t!!.amount, 0.001)
            assertEquals(body, name, t.counterparty)
        }
        check("Your A/C XXXXX561234 has a credit by Transfer of Rs 5,000.00 on 05/12/26 by ANIL SHARMA. Avl Bal Rs 65,000.00.-SBI", TxnType.CREDIT, 5000.0, "ANIL SHARMA")
        check("Your A/C XXXXX561234 has credit for NEFT of Rs 5,000.00 on 05/12/26. Avl Bal Rs 65,000.00.-SBI", TxnType.CREDIT, 5000.0, null)
        check("Your A/C ending 1234 has credit by Cash of Rs 2,000 on 05/12/26.-SBI", TxnType.CREDIT, 2000.0, "Cash")
        check("Your A/C XXXXX561234 has a debit by transfer of Rs 1,500.00 on 05/12/26. Avl Bal Rs 9,000.00.-SBI", TxnType.DEBIT, 1500.0, null)
        check("Your A/C XXXXX561234 has debit for ATM WDL of Rs 1,500.00 on 05/12/26.-SBI", TxnType.DEBIT, 1500.0, "ATM WDL")
        // A footer doesn't hide it.
        check("Your A/C XXXXX561234 has credit for BY SALARY of Rs 50,000.00 on 01/12/26. Get 5% cashback with SBI Card.", TxnType.CREDIT, 50000.0, "SALARY")
    }

    @Test fun creditOnOfferIsNotAnEntry() {
        for (body in listOf(
            "Your A/C XXXXX561234 has credit for purchases of up to Rs 50,000. Apply now.",
            "Your A/C XXXXX561234 has a pre-approved credit for a loan of Rs 5,00,000.",
            "Your card XX1234 has credit for a purchase limit of Rs 50,000.",
            "Your A/C XXXXX561234 has credit for 500 reward points.",
            "Your A/C XXXXX561234 will have credit for BY SALARY of Rs 50,000.00 on 01/12/26.",
            "123456 is the OTP to check whether your A/C XXXXX561234 has credit for BY SALARY of Rs 50,000.00",
        )) assertNull(body, p(body))
    }

    @Test fun aPaymentLodgedOrAskedForIsNotMade() {
        for (body in listOf(
            "Alert!HDFC Bank Mandate reference no: HDFC7000000000000001 issued to Example Clearing Ltd with value Rs. 5000.00 and frequency ADHO is received today for processing.",
            "Dear ABCXXXXX1Z IPO Example Foods Limited : App no 1234567890123456 for Rs 15000.00 received. Refer your registered email id for details- NSEIL",
            "Thank you for choosing MOVERS. Final price for your House Shifting on 23-12-2026 is Rs.9000.To confirm your slot, please make an advance payment of Rs.500.0. Click here to Pay: example.in",
            "Payment of INR 5,000 was received for your ICICI Bank credit card XXXX-1234 on 25-Nov-2026 and you have earned 5,000 coins. Payment will be credited to credit card account within the next 14 minutes.",
        )) assertNull(body, p(body))
    }

    @Test fun aRealPaymentBesideARequestStillCounts() {
        assertEquals(200.0, p("Rs 200 paid to MOVERS. Please make a payment of Rs 300 on delivery.")!!.amount, 0.001)
        assertEquals(TxnType.DEBIT, p("Rs.500.00 debited from A/c XX1234 on 05-12-26 towards IPO Example Foods, App no 123456.")!!.type)
        assertEquals(TxnType.DEBIT, p("INR 100.00 debited to HDFC Bank A/C No XX1234 towards Example Fund under mandate HDFC7000000000000001")!!.type)
    }

    @Test fun moneyOffAPurchaseIsAnOffer() {
        for (body in listOf(
            "Redeem your exclusive offer - Rs.500 Off on purchase of Rs.2490. Shop at stores & website",
            "India's Biggest Sale! Buy 1kg Onion at just Rs.1 on purchase of Rs.499. 25% Off on Cold Drinks",
        )) assertNull(body, p(body))
        assertEquals(450.0, p("Rs 450 spent on Card XX1234 at SHOP. Get Rs.50 off on purchase of Rs.500 next time")!!.amount, 0.001)
    }

    @Test fun aChequePaidFromTheAccountIsADebit() {
        val t = p("Received Chq# 000012 of INR 500.00 for payment on 02-DEC-26. Paid from your HDFC Bank A/c XX1234. Avl Bal INR 9,000.00. Not you? Call 1800")!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(500.0, t.amount, 0.001)
        assertEquals("XX1234", t.account)
        assertNull(t.counterparty)
        // A cheque paid in is still a credit.
        assertEquals(TxnType.CREDIT, p("Rs 500 credited to A/c XX1234 on 02-12-26 by cheque no 000012")!!.type)
    }

    @Test fun accountNamedOnlyByItsBank() {
        assertEquals("XX1234", TransactionParser.accountOf("INR 500.00 debited from HDFC Bank XX1234 on 20-DEC-26. Info: IB FUNDS TRANSFER DR-XXXXXXXXXX9876-ASHA", "HDFCBK"))
        // The other side's number is not the user's.
        assertNull(TransactionParser.accountOf("INR 500.00 received from HDFC Bank XX1234 on 20-DEC-26", "HDFCBK"))
        assertNull(TransactionParser.accountOf("INR 500.00 credited to ICICI Bank XX1234 on 20-DEC-26", "HDFCBK"))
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

    @Test fun accountNeedsWordStartForAc() {
        // "Mac 59990" in an offer is a price, not account 59990.
        assertNull(TransactionParser.accountOf("Phone Rs 19990* Mac 59990* Tab 24990*. T&C apply"))
        assertEquals("XX3456", TransactionParser.accountOf("Rs 500 debited from Ac 123456 on 05-12"))
    }

    @Test fun cardGluedToBankNameStillReads() {
        assertEquals("XX4321", TransactionParser.accountOf("INR 450.00 is spent on your BOBCARD ending 4321 at SHOP"))
    }

    @Test fun anotherBanksAccountIsThePayeeNotTheUser() {
        val neft = "HSBC: Dear HSBC Customer, your NEFT transaction with reference number HSBCN12345678901 " +
            "for INR 5,000.00 has been credited to the HDFC A/c XXXXXXXXXX1234 of RAVI KUMAR on 01-12-2026 at 10:00:00 ."
        assertNull(TransactionParser.parse(neft, "HSBCIN")!!.account)
        // Without a sender there is nothing to compare, so the old reading stays.
        assertEquals("XX1234", TransactionParser.accountOf(neft))
    }

    @Test fun ownBankAccountIsKeptAndFirstOwnNumberWins() {
        assertEquals("XX9876", TransactionParser.accountOf("Sent Rs.100.00 From HDFC Bank A/C *9876 To ICICI Bank A/c XX5555", "HDFCBK"))
        assertEquals("XX5555", TransactionParser.accountOf("Rs 900 sent from your HDFC A/c XX1111 to your ICICI Bank A/c XX5555", "ICICIB"))
    }

    @Test fun walletsMayNameAnyBanksCard() {
        assertEquals("XX4321", TransactionParser.accountOf("Payment of Rs 1200.00 is due today on your Axis Bank Credit Card ending 4321.", "IPAYTM"))
    }

    @Test fun ownUpiIdIsTheAccountWhenNoCardIsNamed() {
        assertEquals("abc@okhdfc", TransactionParser.accountOf("Rs 250 debited via UPI from your VPA abc@okhdfc to swiggy@icici on 05-12"))
    }

    @Test fun otherPartysUpiIdIsNeverTheAccount() {
        assertNull(TransactionParser.accountOf("Rs 250 debited via UPI to VPA swiggy@icici on 05-12. Ref 1234"))
        assertNull(TransactionParser.accountOf("Rs 250 credited on 05-12 from VPA friend@ybl. Ref 1234"))
        assertEquals("XX1234", TransactionParser.accountOf("Rs. 9.00 credited to a/c XXXXXX1234 on 05-12-26 by a/c linked to VPA friend@okaxis"))
    }
}

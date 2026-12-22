package dev.parsely.app.parse

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Made-up messages in the shapes banks use.
class BillParserTest {
    private val received = LocalDate.of(2026, 12, 15)
    private val millis = received.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun parse(body: String, sender: String? = null) = BillParser.parse(body, sender, millis)

    @Test fun statementWithTotalMinimumAndDueDate() {
        val b = parse(
            "Your Credit Card XX1234 statement is generated. Total Amount Due: Rs.12,345.67, " +
                "Minimum Amount Due: Rs.620.00, Payment Due Date: 05-01-2027.",
        )!!
        assertEquals("XX1234", b.account)
        assertEquals(12345.67, b.totalDue, 0.001)
        assertEquals(620.0, b.minimumDue!!, 0.001)
        assertEquals("INR", b.currency)
        assertEquals(LocalDate.of(2027, 1, 5), b.dueDate)
    }

    @Test fun minimumBeforeTotal() {
        val b = parse("Min. due INR 500 and total due INR 9,999 on your card ending 4321. Due by 3-Jan-27")!!
        assertEquals(9999.0, b.totalDue, 0.001)
        assertEquals(500.0, b.minimumDue!!, 0.001)
        assertEquals("XX4321", b.account)
        assertEquals(LocalDate.of(2027, 1, 3), b.dueDate)
    }

    @Test fun creditLimitIsNotTheBill() {
        val b = parse(
            "E-statement of your Credit Card ending 1111 is sent. Credit limit Rs 2,00,000. " +
                "Total Amt Due Rs 4,500; Min Amt Due Rs 225; Payable by 04/01/2027",
        )!!
        assertEquals(4500.0, b.totalDue, 0.001)
        assertEquals(225.0, b.minimumDue!!, 0.001)
        assertEquals(LocalDate.of(2027, 1, 4), b.dueDate)
    }

    @Test fun reminderWithoutLabels() {
        val b = parse("Reminder: Rs 3,200 on your credit card XX9999 is due on 20 Dec. Please pay to avoid charges.")!!
        assertEquals(3200.0, b.totalDue, 0.001)
        assertNull(b.minimumDue)
        assertEquals(LocalDate.of(2026, 12, 20), b.dueDate)
    }

    @Test fun colonBeforeTheAmount() {
        val b = parse("Card XX1234 statement: Total due Rs:4,500.00, Min due Rs:225.00. Due date 05-01-2027")!!
        assertEquals(4500.0, b.totalDue, 0.001)
        assertEquals(225.0, b.minimumDue!!, 0.001)
    }

    @Test fun aHigherLimitOnOfferIsNotTheBill() {
        assertNull(parse("Your SBI Card ending 1234 credit limit can be increased to Rs 2,00,000. Pay your electricity bill with it"))
    }

    @Test fun billOfAmount() {
        val b = parse("Your card bill of INR 7,000 is due on Jan 2, 2027.")!!
        assertEquals(7000.0, b.totalDue, 0.001)
        assertEquals(LocalDate.of(2027, 1, 2), b.dueDate)
    }

    @Test fun dueDateWithoutYearRollsIntoNextYear() {
        // Received mid-December, due "5 Jan": next year.
        val b = parse("Total due on card XX1234 is Rs 100. Due date 5 Jan.")!!
        assertEquals(LocalDate.of(2027, 1, 5), b.dueDate)
    }

    @Test fun compactAndIsoDates() {
        assertEquals(LocalDate.of(2027, 1, 5), parse("Card XX1 total due Rs 10, due date 05JAN2027")!!.dueDate)
        assertEquals(LocalDate.of(2027, 1, 5), parse("Card XX1 total due Rs 10, due date 2027-01-05")!!.dueDate)
    }

    @Test fun statementDateIsNotTheDueDate() {
        val b = parse("Statement dated 10/12/2026 for card XX1234: Total due Rs 900. Due date: 30/12/2026")!!
        assertEquals(LocalDate.of(2026, 12, 30), b.dueDate)
    }

    @Test fun dueDateAfterTheAmount() {
        assertEquals(LocalDate.of(2027, 1, 5), parse("Card XX1234 Total Due: Rs. 4,000 by 05-01-2027. Ignore if paid.")!!.dueDate)
        assertEquals(LocalDate.of(2026, 12, 28), parse("Your card bill of Rs.900 is due on Dec 28.")!!.dueDate)
    }

    @Test fun aDateInTheNextSentenceIsNotTheDueDate() {
        assertNull(parse("Total due on card XX1234 is Rs 900. Statement dated 10/12/2026.")!!.dueDate)
    }

    @Test fun noDueDate() {
        assertNull(parse("Statement for card XX1234 generated. Total due Rs 900.")!!.dueDate)
    }

    @Test fun notBills() {
        // Payment confirmations, a card with no amount, and messages that aren't about a card.
        assertNull(parse("Thank you for your payment of Rs 5,000 towards your Credit Card XX1234."))
        assertNull(parse("Payment of Rs 5,000 received on your credit card XX1234. Total due now Rs 0."))
        assertNull(parse("Your card statement has been sent to your email."))
        assertNull(parse("Electricity bill of Rs 1,200 is due on 5 Jan."))
        assertNull(parse("Your OTP for card XX1234 bill payment of Rs 500 is 123456"))
        assertNull(parse("Convert your card outstanding of Rs 50,000 into EMI. Apply now"))
    }

    @Test fun transactionParserStillSkipsBills() {
        assertNull(TransactionParser.parse("Your Credit Card XX1234 statement is generated. Total Amount Due: Rs.12,345.67, Due Date: 05-01-2027."))
    }
}

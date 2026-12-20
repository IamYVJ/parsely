package dev.parsely.app.model

import dev.parsely.app.data.Sms
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MerchantsTest {

    @Test fun keysDropCaseSuffixesAndGateways() {
        assertEquals("swiggy", Merchants.key("SWIGGY"))
        assertEquals("swiggy", Merchants.key("Swiggy Pvt Ltd"))
        assertEquals("swiggy", Merchants.key("PAYU*SWIGGY"))
        assertEquals("swiggy", Merchants.key("razorpay-swiggy"))
        assertEquals("big basket", Merchants.key("Big Basket (India) Private Limited"))
        assertEquals("", Merchants.key("UPI 123456"))
        assertEquals("swiggy", Merchants.key("swiggy@icici"))
        assertEquals("shop example", Merchants.key("shop.example@okaxis"))
    }

    @Test fun longerKeysGoUnderAShorterOneTheyStartWith() {
        val g = Merchants.groups(listOf("swiggy instamart", "swiggy", "swiggyx", "uber"))
        assertEquals("swiggy", g["swiggy instamart"])
        assertEquals("swiggy", g["swiggy"])
        assertEquals("swiggyx", g["swiggyx"]) // a different word, not a prefix
        assertEquals("uber", g["uber"])
    }

    @Test fun keysSpacedDifferentlyAreOneMerchant() {
        val g = Merchants.groups(listOf("big basket", "bigbasket", "big basket daily"))
        assertEquals(setOf("bigbasket"), g.values.toSet())
    }

    private var nextId = 1L
    private fun e(merchant: String?, amount: Double, type: TxnType = TxnType.DEBIT, currency: String = "INR", transferWith: Long? = null, id: Long = nextId++) =
        Entry(
            sms = Sms(id, "HDFCBK", "", id),
            senderKey = "HDFCBK",
            account = "XX1",
            txn = Transaction(type, amount, currency, merchant, "XX1", null),
            transferWith = transferWith,
        )

    @Test fun topMerchantsAddUpDebitsPerMerchant() {
        val list = listOf(
            e("SWIGGY", 300.0),
            e("Swiggy Ltd", 200.0),
            e("Swiggy", 100.0),
            e("Uber", 900.0),
            e("Refund Co", 50.0, type = TxnType.CREDIT), // credits aren't spending
            e(null, 999.0), // no merchant named
        )
        val top = list.topMerchants()
        assertEquals(listOf("uber", "swiggy"), top.map { it.key })
        val swiggy = top[1]
        assertEquals(600.0, swiggy.amount, 0.001)
        assertEquals(3, swiggy.count)
        assertEquals("SWIGGY", swiggy.name.uppercase())
    }

    @Test fun mostCommonSpellingNamesTheMerchant() {
        val top = listOf(e("Swiggy", 1.0), e("Swiggy", 1.0), e("SWIGGY LTD", 1.0)).topMerchants()
        assertEquals("Swiggy", top.single().name)
    }

    @Test fun transfersWithinTheListAreLeftOut() {
        val a = e("Card bill", 500.0, id = 100, transferWith = 101)
        val b = e(null, 500.0, type = TxnType.CREDIT, id = 101, transferWith = 100)
        assertTrue(listOf(a, b).topMerchants().isEmpty())
        // With the other side outside the list, it's spending here.
        assertEquals(1, listOf(a).topMerchants().size)
    }

    @Test fun onlyTheMainCurrency() {
        val top = listOf(e("Uber", 900.0), e("Hotel", 50.0, currency = "USD")).topMerchants()
        assertEquals(listOf("uber"), top.map { it.key })
    }

    @Test fun isMerchantMatchesTheGroup() {
        assertTrue(e("Swiggy Instamart", 1.0).isMerchant("swiggy"))
        assertTrue(e("PAYU*SWIGGY", 1.0).isMerchant("swiggy"))
        assertFalse(e("Swiggyx", 1.0).isMerchant("swiggy"))
    }
}

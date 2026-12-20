package dev.parsely.app.model

import dev.parsely.app.data.Category
import dev.parsely.app.data.Sms
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {

    @Test fun amountWithoutDecimalsMatchesToTheRupee() {
        val q = SearchQuery("1299")
        assertTrue(q.matches(1299.0, emptyList()))
        assertTrue(q.matches(1299.50, emptyList()))
        assertFalse(q.matches(1300.0, emptyList()))
    }

    @Test fun amountWithDecimalsMatchesExactly() {
        assertTrue(SearchQuery("1299.50").matches(1299.5, emptyList()))
        assertFalse(SearchQuery("1299.50").matches(1299.0, emptyList()))
    }

    @Test fun currencyAndCommasAreIgnoredInAmounts() {
        listOf("₹1,299", "₹ 1,299", "Rs.1299", "rs 1,299", "INR 1299", "1,299").forEach {
            assertTrue(it, SearchQuery(it).matches(1299.0, emptyList()))
        }
    }

    @Test fun textMatchesAnyFieldIgnoringCase() {
        assertTrue(SearchQuery("swiggy").matches(10.0, listOf("SWIGGY BANGALORE")))
        assertFalse(SearchQuery("zomato").matches(10.0, listOf("SWIGGY BANGALORE")))
    }

    @Test fun everyWordMustMatch() {
        val text = listOf("Swiggy", "HDFCBK")
        assertTrue(SearchQuery("swiggy 450").matches(450.0, text))
        assertFalse(SearchQuery("swiggy 451").matches(450.0, text))
        assertFalse(SearchQuery("swiggy hsbc").matches(450.0, text))
    }

    @Test fun aNumberAlsoMatchesText() {
        // Card digits, say.
        assertTrue(SearchQuery("4321").matches(10.0, listOf("XX4321")))
    }

    @Test fun blankQueryMatchesNothing() {
        assertTrue(SearchQuery("  ").isEmpty)
        assertFalse(SearchQuery("").matches(10.0, listOf("anything")))
    }

    private fun e(id: Long, sender: String, account: String?, merchant: String?, amount: Double, body: String = "body", txn: Boolean = true) =
        Entry(
            sms = Sms(id, sender, body, id),
            senderKey = sender,
            account = account,
            txn = if (txn) Transaction(TxnType.DEBIT, amount, "INR", merchant, account, null) else null,
        )

    @Test fun searchesOnlyTransactionsInCategories() {
        val tagged = e(1, "HDFCBK", "XX1111", "Swiggy", 450.0)
        val untagged = e(2, "OTHERB", "XX2222", "Swiggy", 450.0)
        val notTxn = e(3, "HDFCBK", null, null, 0.0, body = "Swiggy offer", txn = false)
        val state = UiState(
            entries = listOf(tagged, untagged, notTxn),
            tags = mapOf("HDFCBK" to "c"),
            categories = listOf(Category("c", "Cards")),
        )
        assertEquals(listOf(tagged), state.search("swiggy"))
    }

    @Test fun searchesCardNamesAndCategoryNames() {
        val a = e(1, "HDFCBK", "XX1111", "Amazon", 99.0)
        val b = e(2, "HDFCBK", "XX2222", "Amazon", 99.0)
        val state = UiState(
            entries = listOf(a, b),
            tags = mapOf("HDFCBK" to "c", "HDFCBK|XX2222" to "t"),
            categories = listOf(Category("c", "Cards"), Category("t", "Travel")),
            cardNames = mapOf("HDFCBK|XX1111" to "Regalia"),
        )
        assertEquals(listOf(a), state.search("regalia"))
        assertEquals(listOf(b), state.search("travel amazon"))
    }
}

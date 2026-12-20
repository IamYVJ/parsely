package dev.parsely.app.model

import dev.parsely.app.data.Category
import dev.parsely.app.data.Label
import dev.parsely.app.data.Sms
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LabelsTest {
    private val food = Label("f", "Food")
    private val travel = Label("t", "Travel")

    @Test fun labelForUsesTheLongestKeyAMerchantStartsWith() {
        val map = mapOf("swiggy" to "f", "swiggy genie" to "t")
        assertEquals("f", labelFor(map, "swiggy"))
        assertEquals("f", labelFor(map, "swiggy instamart"))
        assertEquals("t", labelFor(map, "swiggy genie delivery"))
        assertNull(labelFor(map, "swiggyx"))
        assertNull(labelFor(map, ""))
    }

    private var nextId = 1L
    private fun e(sender: String, merchant: String?, amount: Double, type: TxnType = TxnType.DEBIT, transferWith: Long? = null, id: Long = nextId++) =
        Entry(
            sms = Sms(id, sender, "", id),
            senderKey = sender,
            account = "XX1",
            txn = Transaction(type, amount, "INR", merchant, "XX1", null),
            transferWith = transferWith,
        )

    private fun state(vararg entries: Entry, labels: Map<String, String> = mapOf("swiggy" to "f", "uber" to "t")) = UiState(
        entries = entries.toList(),
        tags = mapOf("HDFCBK" to "c", "HSBCIN" to "d"),
        categories = listOf(Category("c", "Cards"), Category("d", "Debit")),
        labels = listOf(food, travel),
        merchantLabels = labels,
    )

    @Test fun aLabelAppliesAcrossBanks() {
        val a = e("HDFCBK", "SWIGGY", 100.0)
        val b = e("HSBCIN", "Swiggy Ltd", 200.0)
        val s = state(a, b)
        assertEquals(food, s.labelOf(a))
        assertEquals(food, s.labelOf(b))
    }

    @Test fun aDeletedLabelIsNoLabel() {
        val a = e("HDFCBK", "SWIGGY", 100.0)
        assertNull(state(a, labels = mapOf("swiggy" to "gone")).labelOf(a))
    }

    @Test fun spendingByLabelMostFirstThenUnlabelled() {
        val list = listOf(
            e("HDFCBK", "Swiggy", 300.0),
            e("HSBCIN", "Swiggy", 200.0),
            e("HDFCBK", "Uber", 900.0),
            e("HDFCBK", "Corner shop", 50.0),
            e("HDFCBK", null, 25.0),
            e("HDFCBK", "Salary", 99999.0, type = TxnType.CREDIT),
        )
        val by = state(*list.toTypedArray()).spendingByLabel(list)
        assertEquals(listOf("Travel", "Food", null), by.map { it.label?.name })
        assertEquals(500.0, by[1].amount, 0.001)
        assertEquals(2, by[1].count)
        val none = by[2]
        assertEquals(75.0, none.amount, 0.001)
        assertEquals(2, none.count)
        assertEquals(listOf("Corner shop"), none.merchants.map { it.name })
    }

    @Test fun transfersBetweenListedAccountsAreLeftOut() {
        val d = e("HDFCBK", "Card bill", 500.0, id = 100, transferWith = 101)
        val c = e("HSBCIN", null, 500.0, type = TxnType.CREDIT, id = 101, transferWith = 100)
        assertEquals(emptyList<LabelTotal>(), state(d, c).spendingByLabel(listOf(d, c)))
    }

    @Test fun searchFindsLabels() {
        val a = e("HDFCBK", "Swiggy", 100.0)
        val b = e("HDFCBK", "Uber", 100.0)
        assertEquals(listOf(a), state(a, b).search("food"))
    }
}

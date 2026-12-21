package dev.parsely.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetTest {
    @Test fun underBudget() {
        val u = Totals(spent = mapOf("INR" to 8000.0), received = emptyMap(), count = 3).budgetUse(10000.0)!!
        assertFalse(u.isOver)
        assertEquals(2000.0, u.left, 0.001)
        assertEquals(0.8, u.fraction, 0.001)
    }

    @Test fun overBudget() {
        val u = BudgetUse(limit = 10000.0, spent = 11200.0)
        assertTrue(u.isOver)
        assertEquals(1200.0, u.over, 0.001)
        assertEquals(0.0, u.left, 0.001)
    }

    @Test fun otherCurrenciesDoNotCount() {
        val u = Totals(spent = mapOf("USD" to 50.0), received = emptyMap(), count = 1).budgetUse(100.0)!!
        assertEquals(0.0, u.spent, 0.001)
    }

    @Test fun noBudgetNoUse() {
        assertNull(Totals(emptyMap(), emptyMap(), 0).budgetUse(null))
    }

    @Test fun parsesTypedBudgets() {
        assertEquals(10000.0, parseBudget("10000")!!, 0.001)
        assertEquals(10000.0, parseBudget("10,000")!!, 0.001)
        assertEquals(10000.5, parseBudget("₹ 10,000.50")!!, 0.001)
        assertEquals(500.0, parseBudget("Rs.500")!!, 0.001)
        assertNull(parseBudget(""))
        assertNull(parseBudget("0"))
        assertNull(parseBudget("-5"))
        assertNull(parseBudget("abc"))
    }
}

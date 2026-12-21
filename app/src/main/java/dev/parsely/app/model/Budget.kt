package dev.parsely.app.model

import kotlin.math.max

/** How much of a monthly budget, in rupees, has been spent. */
data class BudgetUse(val limit: Double, val spent: Double) {
    val left: Double get() = max(0.0, limit - spent)
    val over: Double get() = max(0.0, spent - limit)
    val isOver: Boolean get() = spent > limit

    /** Share of the budget spent: 1 when it is all used, more when over. */
    val fraction: Double get() = if (limit <= 0.0) 0.0 else spent / limit
}

/** Rupees spent in these totals against [limit], or null without a budget. Other currencies don't count. */
fun Totals.budgetUse(limit: Double?): BudgetUse? = limit?.let { BudgetUse(it, spent["INR"] ?: 0.0) }

/** Reads a budget typed by the user: "10000", "10,000", "₹10,000.50". Null if it isn't a positive amount. */
fun parseBudget(text: String): Double? =
    text.replace(Regex("""[₹,\s]|(?i)rs\.?|(?i)inr"""), "").toDoubleOrNull()?.takeIf { it > 0.0 && it.isFinite() }

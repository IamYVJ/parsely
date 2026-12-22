package dev.parsely.app.data

import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType

/** What the user said about a message the parser misread. Kept by [Sms.key], so it survives reading the inbox again. */
data class Correction(
    /** The message is not a transaction at all. */
    val ignored: Boolean = false,
    /** The right direction, when the parser had the other one. */
    val type: TxnType? = null,
    /** The right amount, in the currency the parser read. */
    val amount: Double? = null,
) {
    /** [t] as the user says it is, or null when it is no transaction. */
    fun applyTo(t: Transaction): Transaction? = when {
        ignored -> null
        // Turned round, it is no longer the refund or card payment it was read as.
        type != null && type != t.type -> t.copy(type = type, amount = amount ?: t.amount, refund = false, cardPayment = false)
        else -> t.copy(amount = amount ?: t.amount)
    }

    companion object {
        /** The correction that turns [t] into [type] and [amount], or null when it already says so. */
        fun between(t: Transaction, type: TxnType, amount: Double): Correction? {
            val c = Correction(
                type = type.takeIf { it != t.type },
                amount = amount.takeIf { Math.round(it * 100) != Math.round(t.amount * 100) },
            )
            return c.takeIf { it != Correction() }
        }
    }
}

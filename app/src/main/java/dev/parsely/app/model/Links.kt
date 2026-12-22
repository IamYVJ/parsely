package dev.parsely.app.model

import dev.parsely.app.parse.Banks
import dev.parsely.app.parse.RefundCandidate
import dev.parsely.app.parse.Refunds
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TransferCandidate
import dev.parsely.app.parse.Transfers

/**
 * Ties transactions together: money moved between the user's own accounts ([Entry.transferWith])
 * and refunds to the purchases they give money back for ([Entry.refundOf], [Entry.refunded]).
 * A refund is never a transfer, and a transfer is never refunded.
 */
fun linkEntries(entries: List<Entry>): List<Entry> {
    val pairs = Transfers.pair(
        entries.mapNotNull { e ->
            e.txn?.takeIf { !it.refund }?.let {
                TransferCandidate(e.sms.id, e.sms.date, it.type, it.amount, it.currency, e.account, e.bank, it.cardPayment, it.ref, partyOf(it))
            }
        },
    )
    val refunds = Refunds.match(
        entries.mapNotNull { e ->
            e.txn?.takeIf { e.sms.id !in pairs }?.let {
                RefundCandidate(
                    e.sms.id, e.senderKey, e.sms.date, it.type, it.amount, it.currency, e.account,
                    it.counterparty?.let { n -> Merchants.key(n) }?.ifEmpty { null }, it.refund,
                )
            }
        },
        Merchants::same,
    )
    if (pairs.isEmpty() && refunds.isEmpty()) return entries
    val byId = entries.associateBy { it.sms.id }
    val refunded = HashMap<Long, Double>()
    for ((r, d) in refunds) refunded[d] = (refunded[d] ?: 0.0) + byId.getValue(r).txn!!.amount
    return entries.map { e ->
        val id = e.sms.id
        when {
            id in pairs -> e.copy(transferWith = pairs[id])
            // A refund that names no card goes back to the card of its purchase.
            id in refunds -> byId.getValue(refunds.getValue(id)).let { d ->
                e.copy(refundOf = RefundLink(d.sms.id, d.sms.date, d.txn?.counterparty), account = e.account ?: d.account)
            }
            id in refunded -> e.copy(refunded = refunded.getValue(id))
            else -> e
        }
    }
}

/** Who [t] names, or null when it is only a bank or a word such as "payment", which says nothing about whose money it is. */
private fun partyOf(t: Transaction): String? =
    t.counterparty?.let { Merchants.key(it) }
        ?.takeIf { it.any(Char::isLetter) && it !in Refunds.generic && Banks.lastNamedIn(it) == null }

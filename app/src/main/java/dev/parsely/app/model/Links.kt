package dev.parsely.app.model

import dev.parsely.app.data.Correction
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
 *
 * Several messages about one payment ([Entry.sameAs]) are linked as one. The user's [corrections], by
 * message key, are made first and hold for every message about the payment.
 */
fun linkEntries(entries: List<Entry>, corrections: Map<String, Correction> = emptyMap()): List<Entry> {
    // Told by what the messages say, so correcting one of a pair doesn't make them two payments.
    val same = samePayments(entries)
    return link(if (corrections.isEmpty()) entries else correct(entries, same, corrections), same)
}

private fun correct(entries: List<Entry>, same: Map<Long, Long>, corrections: Map<String, Correction>): List<Entry> {
    val own = entries.filter { it.txn != null }.mapNotNull { e -> corrections[e.sms.key]?.let { (same[e.sms.id] ?: e.sms.id) to it } }.toMap()
    if (own.isEmpty()) return entries
    return entries.map { e ->
        val t = e.txn ?: return@map e
        val c = own[same[e.sms.id] ?: e.sms.id] ?: return@map e
        e.copy(txn = c.applyTo(t), correction = c, original = t)
    }
}

private fun link(entries: List<Entry>, same: Map<Long, Long>): List<Entry> {
    if (same.isEmpty()) return linkPayments(entries)
    val linked = linkPayments(entries.filter { (same[it.sms.id] ?: it.sms.id) == it.sms.id }).associateBy { it.sms.id }
    return entries.map { e ->
        val payment = same[e.sms.id] ?: return@map linked.getValue(e.sms.id)
        val l = linked.getValue(payment)
        e.copy(account = e.account ?: l.account, transferWith = l.transferWith, refundOf = l.refundOf, refunded = l.refunded, sameAs = payment)
    }
}

private const val SAME_PAYMENT_MS = 2L * 24 * 60 * 60 * 1000

/**
 * Messages that repeat a payment, such as a bank's two alerts for one UPI payment or a wallet's and
 * the bank's: the same payment number, direction and amount within two days. Each such message's id,
 * to the id of the one that says the most. Messages that give no number are never taken for repeats.
 */
private fun samePayments(entries: List<Entry>): Map<Long, Long> {
    val out = HashMap<Long, Long>()
    entries.filter { it.txn?.ref != null }
        .groupBy { e -> e.txn!!.let { listOf(it.ref, it.type, Math.round(it.amount * 100), it.currency) } }
        .values.filter { it.size > 1 }
        .forEach { list ->
            var rest = list.sortedBy { it.sms.date }
            while (rest.size > 1) {
                val first = rest.first()
                val group = rest.filter { it.sms.date - first.sms.date <= SAME_PAYMENT_MS && sameAccount(it.account, first.account) }
                if (group.size > 1) {
                    val best = group.maxByOrNull { e ->
                        val t = e.txn!!
                        listOf(t.refund, e.account != null, t.counterparty != null, t.balance != null).count { it }
                    }!!
                    group.forEach { out[it.sms.id] = best.sms.id }
                }
                rest = rest - group.toSet()
            }
        }
    return out
}

/** Whether [a] and [b] can be one account: the same digits, as far as both show them, or one not given. */
private fun sameAccount(a: String?, b: String?): Boolean {
    if (a == null || b == null || a == b) return true
    val x = a.removePrefix("XX")
    val y = b.removePrefix("XX")
    return x.endsWith(y) || y.endsWith(x)
}

private fun linkPayments(entries: List<Entry>): List<Entry> {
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
                    e.sms.id, e.bank, e.sms.date, it.type, it.amount, it.currency, e.account,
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

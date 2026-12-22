package dev.parsely.app.model

import dev.parsely.app.data.Tags

/** An amount in one currency. */
data class Money(val amount: Double, val currency: String)

/** One card's line in "By card": its card key, totals, and the latest available amount. */
data class CardSummary(val key: String, val totals: Totals, val available: Money?)

/** The account part of a card key for messages that name no card. */
const val NO_CARD = ""

/** The card an entry is grouped under in a category: sender key and account, so banks stay apart. */
fun Entry.cardKey(): String = Tags.accountKey(senderKey, account ?: NO_CARD)

/**
 * A card key as shown: the card's name, "No card named", and the sender in front
 * when [withSender] (a category fed by more than one sender).
 */
fun cardLabel(key: String, withSender: Boolean, name: (senderKey: String, account: String) -> String): String {
    val sender = key.substringBefore('|')
    val account = key.substringAfter('|')
    val card = if (account == NO_CARD) "No card named" else name(sender, account)
    return if (withSender) "$sender $card" else card
}

/** Whether these entries' transactions come from more than one sender. */
fun List<Entry>.manySenders(): Boolean = filter { it.txn != null }.map { it.senderKey }.distinct().size > 1

/** Card keys in these entries' transactions, most used first. */
fun List<Entry>.cardKeys(): List<String> =
    filter { it.txn != null }.groupingBy { it.cardKey() }.eachCount()
        .entries.sortedByDescending { it.value }.map { it.key }

/**
 * The latest balance or limit reported for card [key]. Entries are newest first.
 * None for messages that name no card: their balances may be from different accounts.
 */
fun List<Entry>.latestAvailable(key: String): Money? =
    firstOrNull { it.account != null && it.cardKey() == key && it.txn?.balance != null }
        ?.txn?.let { Money(it.balance!!, it.balanceCurrency) }

/**
 * "By card" lines for [cards]: totals from [period] (e.g. one month), latest available amount from
 * [all]. Cards with no transactions in [period] are left out.
 */
fun cardSummaries(all: List<Entry>, period: List<Entry>, cards: List<String>): List<CardSummary> =
    cards.mapNotNull { k ->
        val t = period.filter { it.cardKey() == k }.totals()
        if (t.count == 0) null else CardSummary(k, t, all.latestAvailable(k))
    }

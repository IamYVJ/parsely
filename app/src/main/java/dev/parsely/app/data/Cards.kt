package dev.parsely.app.data

/** A card or account seen in a sender's messages. */
data class AccountInfo(val account: String, val count: Int, val txnCount: Int)

/**
 * Rules for the cards and accounts of a sender: names, reissued cards merged into one,
 * and cards that showed up since the user last looked. Plain Kotlin so it can be unit tested.
 *
 * Everything is keyed by [Tags.accountKey] ("HDFCBK|XX1234"), so "XX1234" at two banks stays apart.
 */
object Cards {
    /** A card needs this many transactions to be listed up front; fewer is often a misread number. */
    const val MIN_TXNS = 2

    fun nameOf(names: Map<String, String>, senderKey: String, account: String): String =
        names[Tags.accountKey(senderKey, account)] ?: account

    /** The card [account] was merged into, following a chain of merges; [account] itself if none. */
    fun resolve(aliases: Map<String, String>, senderKey: String, account: String): String {
        var a = account
        repeat(8) { // a chain longer than this would be a cycle
            a = aliases[Tags.accountKey(senderKey, a)] ?: return a
        }
        return a
    }

    /** [raw] cards with merged ones folded into the card they were merged into, most used first. */
    fun group(raw: List<AccountInfo>, resolve: (String) -> String): List<AccountInfo> =
        raw.groupBy { resolve(it.account) }
            .map { (acct, list) -> AccountInfo(acct, list.sumOf { it.count }, list.sumOf { it.txnCount }) }
            .sortedByDescending { it.txnCount }

    /**
     * Cards of a split sender that are not placed yet: used in a few transactions, not tagged,
     * and not there the last time the sender's tags were saved. A sender tagged Together needs
     * nothing, since its sender tag already covers every card.
     */
    fun newCards(
        tags: Map<String, String>,
        known: Set<String>,
        senderKey: String,
        accounts: List<AccountInfo>,
    ): List<String> {
        val split = Tags.accountTags(tags, senderKey)
        if (split.isEmpty()) return emptyList()
        return accounts.filter {
            it.txnCount >= MIN_TXNS && it.account !in split && Tags.accountKey(senderKey, it.account) !in known
        }.map { it.account }
    }

    /** The parts of a whole-app map that belong to [senderKey], with the sender prefix taken off. */
    fun forSender(map: Map<String, String>, senderKey: String): Map<String, String> =
        Tags.accountTags(map, senderKey)

    /** [map] with the parts for [senderKey] replaced by [mine] (keyed by account). */
    fun withSender(map: Map<String, String>, senderKey: String, mine: Map<String, String>): Map<String, String> {
        val prefix = Tags.accountKey(senderKey, "")
        return map.filterKeys { !it.startsWith(prefix) } + mine.mapKeys { Tags.accountKey(senderKey, it.key) }
    }
}

/**
 * What the tag dialog is changing for one sender, applied all at once on Save.
 * Maps are keyed by account ("XX1234"); category ids in it are final ids.
 */
data class SenderEdit(
    /** Category for the sender as a whole. */
    val whole: String?,
    /** Account to category id, for cards that go somewhere else. Empty when Together. */
    val perAccount: Map<String, String>,
    /** Account to the name the user gave it. */
    val names: Map<String, String>,
    /** Old account to the account it was merged into. */
    val aliases: Map<String, String>,
) {
    fun resolve(account: String): String {
        var a = account
        repeat(8) { a = aliases[a] ?: return a }
        return a
    }

    /** Cards merged into [account], directly or through another merge. */
    fun mergedInto(account: String): List<String> =
        aliases.keys.filter { it != account && resolve(it) == account }.sorted()

    fun rename(account: String, name: String): SenderEdit =
        copy(names = if (name.isBlank()) names - account else names + (account to name.trim()))

    /**
     * Treats [from] as the same card as [into], e.g. a reissued card. Its tag and name move to
     * [into] unless [into] has its own, and anything merged into [from] follows it.
     */
    fun merge(from: String, into: String): SenderEdit {
        val target = resolve(into)
        if (from == target) return this
        val tag = perAccount[from]
        val name = names[from]
        return copy(
            perAccount = (perAccount - from).let { if (tag != null && target !in it) it + (target to tag) else it },
            names = (names - from).let { if (name != null && target !in it) it + (target to name) else it },
            aliases = aliases.mapValues { (_, v) -> if (v == from) target else v } + (from to target),
        )
    }

    /** Undoes [merge] for [from]: it is its own card again. */
    fun separate(from: String): SenderEdit = copy(aliases = aliases - from)
}

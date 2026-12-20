package dev.parsely.app.data

/**
 * How tags map messages to categories. Plain Kotlin so it can be unit tested.
 *
 * A tag key is either a sender key ("HDFCBK"), which covers every message from that sender,
 * or a sender key and an account ("HDFCBK|XX1234"), which covers only that card or account.
 * An account tag wins over the sender tag, so one sender can be split across categories.
 */
object Tags {
    private const val SEP = '|'

    fun accountKey(senderKey: String, account: String): String = "$senderKey$SEP$account"

    /** The category a message from [senderKey], about [account] if known, belongs to. */
    fun categoryOf(tags: Map<String, String>, senderKey: String, account: String?): String? =
        account?.let { tags[accountKey(senderKey, it)] } ?: tags[senderKey]

    /** Account to category id, for the accounts of [senderKey] that have their own tag. */
    fun accountTags(tags: Map<String, String>, senderKey: String): Map<String, String> {
        val prefix = "$senderKey$SEP"
        return tags.filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) }
    }

    fun isSplit(tags: Map<String, String>, senderKey: String): Boolean =
        accountTags(tags, senderKey).isNotEmpty()

    fun isTagged(tags: Map<String, String>, senderKey: String): Boolean =
        tags[senderKey] != null || isSplit(tags, senderKey)

    /** Whether any message of [senderKey] can land in [categoryId]. */
    fun senderIn(tags: Map<String, String>, senderKey: String, categoryId: String): Boolean =
        tags[senderKey] == categoryId || accountTags(tags, senderKey).containsValue(categoryId)

    /**
     * [tags] with every tag of [senderKey] replaced: [whole] for the sender as a whole, and
     * [accounts] (account to category id) for the cards or accounts that go elsewhere.
     */
    fun withSender(
        tags: Map<String, String>,
        senderKey: String,
        whole: String?,
        accounts: Map<String, String>,
    ): Map<String, String> {
        val prefix = "$senderKey$SEP"
        val out = tags.filterKeys { it != senderKey && !it.startsWith(prefix) }.toMutableMap()
        if (whole != null) out[senderKey] = whole
        // Kept even when it matches the sender tag: the user picked it for that card,
        // and it should stay put if "Everything else" changes later.
        accounts.forEach { (acct, id) -> out[accountKey(senderKey, acct)] = id }
        return out
    }
}

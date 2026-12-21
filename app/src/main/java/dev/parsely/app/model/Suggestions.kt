package dev.parsely.app.model

import dev.parsely.app.data.Category
import dev.parsely.app.data.Tags
import dev.parsely.app.parse.Banks

/** What a suggestion needs to know about a sender. */
data class SuggestSender(val key: String, val txnCount: Int, val accounts: List<String>)

/**
 * A one-tap tag for an untagged sender: an existing category ([categoryId]) or a new one named [newName].
 */
data class TagSuggestion(
    val senderKey: String,
    val categoryId: String?,
    val newName: String?,
    val reason: Reason,
    /** The sender's transactions, to show how much a suggestion would bring in. */
    val txnCount: Int = 0,
) {
    enum class Reason {
        /** One of its cards is already in a category, under another sender of the same bank. */
        SAME_CARD,
        /** The bank's other senders are all in one category. */
        SAME_BANK,
        /** A bank with no category yet: an existing category named after it, or a new one. */
        BANK,
    }

    /** Remembered when the user says no, so it isn't offered again; a different suggestion still can be. */
    val dismissKey: String get() = "$senderKey>${categoryId ?: "new:$newName"}"
}

/**
 * Suggests a category for senders that aren't tagged yet. Plain Kotlin, so it can be unit tested.
 *
 * Only bank senders whose messages name a card or account are suggested: a bank's name in a
 * sender key alone (its insurance or fund arm, say) is not enough. When the signs disagree,
 * for example the bank's cards are in different categories, nothing is suggested and the user
 * picks in the tag dialog.
 */
object Suggestions {
    fun suggest(
        senders: List<SuggestSender>,
        tags: Map<String, String>,
        categories: List<Category>,
        dismissed: Set<String> = emptySet(),
    ): List<TagSuggestion> {
        val ids = categories.mapTo(HashSet()) { it.id }
        val bankOf = senders.associate { it.key to Banks.ofSender(it.key) }
        return senders.mapNotNull { s ->
            if (s.txnCount == 0 || s.accounts.isEmpty() || Tags.isTagged(tags, s.key)) return@mapNotNull null
            val bank = bankOf[s.key] ?: return@mapNotNull null
            val sameBank = senders.filter { it.key != s.key && bankOf[it.key] == bank }
            val suggestion = sameCard(s, sameBank, tags, ids)
                ?: sameBankTags(s, sameBank, tags, ids)
                ?: bankCategory(s, bank, categories)
            suggestion?.takeIf { it !== NONE && it.dismissKey !in dismissed }?.copy(txnCount = s.txnCount)
        }
    }

    /** Null when no card is shared, and [NONE] when shared cards are in different categories. */
    private fun sameCard(
        s: SuggestSender,
        others: List<SuggestSender>,
        tags: Map<String, String>,
        ids: Set<String>,
    ): TagSuggestion? {
        val found = others.flatMap { o ->
            o.accounts.filter { it in s.accounts }.mapNotNull { Tags.categoryOf(tags, o.key, it) }
        }.filter { it in ids }.toSet()
        return when (found.size) {
            0 -> null
            1 -> TagSuggestion(s.key, found.single(), null, TagSuggestion.Reason.SAME_CARD)
            else -> NONE
        }
    }

    private fun sameBankTags(
        s: SuggestSender,
        others: List<SuggestSender>,
        tags: Map<String, String>,
        ids: Set<String>,
    ): TagSuggestion? {
        val found = others.flatMap { o ->
            listOfNotNull(tags[o.key]) + Tags.accountTags(tags, o.key).values
        }.filter { it in ids }.toSet()
        return when (found.size) {
            0 -> null
            1 -> TagSuggestion(s.key, found.single(), null, TagSuggestion.Reason.SAME_BANK)
            else -> NONE
        }
    }

    private fun bankCategory(s: SuggestSender, bank: String, categories: List<Category>): TagSuggestion? {
        val rx = Banks.nameRegex(bank)
        val named = if (rx == null) emptyList() else categories.filter { rx.containsMatchIn(it.name) }
        if (named.size > 1) return null
        named.singleOrNull()?.let { return TagSuggestion(s.key, it.id, null, TagSuggestion.Reason.BANK) }
        val name = Banks.displayName(bank) ?: return null
        return TagSuggestion(s.key, null, name, TagSuggestion.Reason.BANK)
    }

    /** Marks "the signs disagree": stops the search and suggests nothing. */
    private val NONE = TagSuggestion("", null, null, TagSuggestion.Reason.BANK)
}

/** Suggestions that put senders in the same category, offered together: "HDFC Bank · 3 senders". */
data class SuggestionGroup(val categoryId: String?, val newName: String?, val items: List<TagSuggestion>) {
    val key: String get() = categoryId ?: "new:$newName"
    val senderKeys: List<String> get() = items.map { it.senderKey }
    val txnCount: Int get() = items.sumOf { it.txnCount }
}

/**
 * One group per category. Groups going into a category the user already has come first, being the
 * likeliest to be right; then the ones with the most transactions.
 */
fun List<TagSuggestion>.grouped(): List<SuggestionGroup> =
    groupBy { it.categoryId to it.newName }
        .map { (k, l) -> SuggestionGroup(k.first, k.second, l.sortedByDescending { it.txnCount }) }
        .sortedWith(compareBy<SuggestionGroup> { it.categoryId == null }.thenByDescending { it.txnCount }.thenBy { it.key })

val UiState.tagSuggestions: List<SuggestionGroup>
    get() = Suggestions.suggest(
        senders.map { s -> SuggestSender(s.key, s.txnCount, s.accounts.map { it.account }) },
        tags,
        categories,
        dismissedSuggestions,
    ).grouped()

/** The name a group's senders would be tagged with. */
fun UiState.targetName(g: SuggestionGroup): String =
    g.newName ?: categories.firstOrNull { it.id == g.categoryId }?.name.orEmpty()

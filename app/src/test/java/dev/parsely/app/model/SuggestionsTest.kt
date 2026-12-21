package dev.parsely.app.model

import dev.parsely.app.data.Category
import dev.parsely.app.model.TagSuggestion.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionsTest {
    private val cards = Category("c1", "Cards")
    private val bills = Category("c2", "Bills")

    private fun s(key: String, vararg accounts: String, txns: Int = 5) = SuggestSender(key, txns, accounts.toList())

    private fun only(
        senders: List<SuggestSender>,
        tags: Map<String, String> = emptyMap(),
        categories: List<Category> = emptyList(),
        dismissed: Set<String> = emptySet(),
    ): TagSuggestion? = Suggestions.suggest(senders, tags, categories, dismissed).singleOrNull()

    @Test fun aNewBankGetsANewCategoryNamedAfterIt() {
        val got = only(listOf(s("HDFCBK", "XX1111")))!!
        assertEquals("HDFC Bank", got.newName)
        assertNull(got.categoryId)
        assertEquals(Reason.BANK, got.reason)
    }

    @Test fun anExistingCategoryNamedAfterTheBankIsReused() {
        val hdfc = Category("h", "My hdfc card")
        val got = only(listOf(s("HDFCBK", "XX1111")), categories = listOf(cards, hdfc))!!
        assertEquals("h", got.categoryId)
        assertEquals(Reason.BANK, got.reason)
    }

    @Test fun twoCategoriesNamedAfterTheBankSuggestNothing() {
        val a = Category("a", "HDFC salary")
        val b = Category("b", "HDFC card")
        assertNull(only(listOf(s("HDFCBK", "XX1111")), categories = listOf(a, b)))
    }

    @Test fun aCardAlreadyTaggedUnderAnotherSenderOfTheBankWins() {
        val senders = listOf(s("HDFCBK", "XX1111", "XX2222"), s("HDFCBN", "XX2222"))
        val tags = mapOf("HDFCBK" to "c1", "HDFCBK|XX2222" to "c2")
        val got = only(senders, tags, listOf(cards, bills))!!
        assertEquals("HDFCBN", got.senderKey)
        assertEquals("c2", got.categoryId)
        assertEquals(Reason.SAME_CARD, got.reason)
    }

    @Test fun theBanksOtherSendersInOneCategoryAreFollowed() {
        val senders = listOf(s("ICICIB", "XX1111"), s("ICICIT", "XX3333"))
        val got = only(senders, mapOf("ICICIB" to "c1"), listOf(cards))!!
        assertEquals("ICICIT", got.senderKey)
        assertEquals("c1", got.categoryId)
        assertEquals(Reason.SAME_BANK, got.reason)
    }

    @Test fun aBankSplitAcrossCategoriesSuggestsNothing() {
        val senders = listOf(s("AXISBK", "XX1111", "XX3333"), s("AXISMR", "XX7777"))
        val tags = mapOf("AXISBK|XX1111" to "c1", "AXISBK|XX3333" to "c2")
        assertNull(only(senders, tags, listOf(cards, bills)))
    }

    @Test fun aSharedCardInTwoCategoriesSuggestsNothing() {
        val senders = listOf(s("SBIINB", "XX1111"), s("SBICRD", "XX1111"), s("SBIUPI", "XX1111"))
        val tags = mapOf("SBIINB" to "c1", "SBICRD" to "c2")
        assertNull(only(senders, tags, listOf(cards, bills)))
    }

    @Test fun skipsTaggedSendersAndOnesWithoutTransactionsOrCards() {
        val senders = listOf(
            s("HDFCBK", "XX1111"), // tagged
            s("KOTAKB", "XX1111", txns = 0), // no transactions
            s("AXISMF"), // no card or account named: perhaps the bank's fund arm
            s("AMAZON", "XX1111"), // not a bank
        )
        assertTrue(Suggestions.suggest(senders, mapOf("HDFCBK" to "c1"), listOf(cards)).isEmpty())
    }

    @Test fun aTagForADeletedCategoryIsIgnored() {
        val senders = listOf(s("ICICIB", "XX1111"), s("ICICIT", "XX3333"))
        val got = only(senders, mapOf("ICICIB" to "gone"), listOf(cards))!!
        assertEquals("ICICI Bank", got.newName)
    }

    @Test fun aDismissedSuggestionStaysAwayButAnotherCanShow() {
        val one = listOf(s("HDFCBK", "XX1111"))
        val first = only(one)!!
        assertNull(only(one, dismissed = setOf(first.dismissKey)))
        val hdfc = Category("h", "HDFC")
        assertEquals("h", only(one, categories = listOf(hdfc), dismissed = setOf(first.dismissKey))!!.categoryId)
    }

    @Test fun existingCategoriesFirstThenTheBusiestBanks() {
        val senders = listOf(
            s("AXISBK", "XX1111", txns = 50),
            s("ICICIB", "XX2222", txns = 5), s("ICICIT", "XX2222", txns = 30),
            s("HDFCBK", "XX3333", txns = 2), s("HDFCBN", "XX4444", txns = 1),
        )
        val groups = Suggestions.suggest(senders, mapOf("HDFCBK" to "c1"), listOf(cards)).grouped()
        assertEquals(listOf("c1", "new:Axis Bank", "new:ICICI Bank"), groups.map { it.key })
        assertEquals(35, groups[2].txnCount)
        assertEquals(listOf("ICICIT", "ICICIB"), groups[2].senderKeys)
    }
}

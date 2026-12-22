package dev.parsely.app.data

import dev.parsely.app.model.Entry
import dev.parsely.app.model.UiState
import dev.parsely.app.model.linkEntries
import dev.parsely.app.model.totals
import dev.parsely.app.parse.SenderKey
import dev.parsely.app.parse.TransactionParser
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryTest {
    private fun sms(id: Long, date: Long, body: String = "Rs 100 debited from A/c XX1234 on 05-12-26", address: String = "AD-HDFCBK-S") =
        Sms(id, address, body, date)

    private fun state(list: List<Sms>, corrections: Map<String, Correction> = emptyMap()) = UiState(
        entries = linkEntries(
            list.map { m -> SenderKey.of(m.address).let { k -> TransactionParser.parse(m.body, k).let { t -> Entry(m, k, t?.account, t) } } },
            corrections,
        ),
        tags = mapOf("HDFCBK" to "c"),
        categories = listOf(Category("c", "Bank")),
        corrections = corrections,
    )

    @Test fun aSavedMessageStillInTheInboxCountsOnce() {
        val inbox = listOf(sms(9, 300), sms(8, 200), sms(7, 100))
        val saved = listOf(sms(-1, 100), sms(-2, 200), sms(-3, 300))
        assertEquals(inbox, withSaved(inbox, saved))
        assertEquals(mapOf("INR" to 300.0), state(withSaved(inbox, saved)).entriesFor("c").totals().spent)
    }

    @Test fun aDeletedMessageKeepsItsTransactionInOrder() {
        val all = withSaved(listOf(sms(9, 300), sms(7, 100)), listOf(sms(-1, 100), sms(-2, 200), sms(-3, 300)))
        assertEquals(listOf(9L, -2L, 7L), all.map { it.id })
        val s = state(all)
        assertEquals(mapOf("INR" to 300.0), s.entriesFor("c").totals().spent)
        assertEquals(1, s.deletedCount)
        assertEquals(3, withSaved(emptyList(), listOf(sms(-1, 100), sms(-2, 200), sms(-3, 300))).size)
    }

    @Test fun theSameWordsAtAnotherTimeAreAnotherPayment() {
        assertEquals(2, withSaved(listOf(sms(9, 300)), listOf(sms(-1, 100))).size)
        // Two messages in one moment, one of them deleted.
        val other = "Rs 200 debited from A/c XX1234 on 05-12-26"
        assertEquals(2, withSaved(listOf(sms(9, 300)), listOf(sms(-1, 300), sms(-2, 300, other))).size)
    }

    @Test fun aNewPrefixOrNumberIsStillTheSameMessage() {
        assertEquals(1, withSaved(listOf(sms(50, 300, address = "VM-HDFCBK-T")), listOf(sms(-1, 300))).size)
    }

    @Test fun onlyTransactionsInACategoryAreKept() {
        val list = listOf(
            sms(1, 100),
            sms(2, 200, "Your statement is ready"),
            sms(3, 300, address = "AD-ICICIB-S"), // not tagged
            sms(-4, 400), // saved already
        )
        assertEquals(listOf(1L), state(list).messagesToKeep().map { it.id })
        // One marked as not a transaction is kept too: undoing that needs it.
        val key = list[0].key
        assertEquals(listOf(1L), state(list, mapOf(key to Correction(ignored = true))).messagesToKeep().map { it.id })
    }

    @Test fun aCorrectionHoldsAfterTheMessageIsDeleted() {
        val m = sms(1, 100)
        val s = state(withSaved(emptyList(), listOf(sms(-1, 100))), mapOf(m.key to Correction(amount = 150.0)))
        assertEquals(mapOf("INR" to 150.0), s.entriesFor("c").totals().spent)
    }
}

package dev.parsely.app.model

import dev.parsely.app.data.Category
import dev.parsely.app.data.Sms
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTest {

    private fun millis(ym: String, day: Int = 10): Long =
        YearMonth.parse(ym).atDay(day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private var nextId = 1L
    private fun e(
        sender: String,
        account: String?,
        type: TxnType?,
        amount: Double = 100.0,
        ym: String = "2026-12",
        balance: Double? = null,
        transferWith: Long? = null,
        id: Long = nextId++,
    ) = Entry(
        sms = Sms(id, sender, "body", millis(ym)),
        senderKey = sender,
        account = account,
        txn = type?.let { Transaction(it, amount, "INR", null, account, balance) },
        transferWith = transferWith,
    )

    @Test fun entriesForSetsCountEachEntryOnce() {
        val a = e("HDFCBK", "XX1", TxnType.DEBIT)
        val b = e("HDFCBK", "XX2", TxnType.DEBIT)
        val c = e("HSBCIN", "XX9", TxnType.DEBIT)
        val state = UiState(
            entries = listOf(a, b, c),
            tags = mapOf("HDFCBK" to "savings", "HDFCBK|XX2" to "cards", "HSBCIN" to "cards"),
            categories = listOf(Category("savings", "Savings"), Category("cards", "Cards")),
        )
        assertEquals(listOf(b, c), state.entriesFor("cards"))
        assertEquals(listOf(a, b, c), state.entriesFor(setOf("cards", "savings")))
    }

    @Test fun homeAddsUpEveryCategoryUntilSomeArePicked() {
        val all = UiState(categories = listOf(Category("a", "A"), Category("b", "B"), Category("c", "C")))
        assertEquals(setOf("a", "b", "c"), all.combinedIds)
        // Taking one out of all leaves the others.
        assertEquals(setOf("b", "c"), all.combinedToggling("a"))
        val two = all.copy(combined = setOf("b", "c", "deleted"))
        assertEquals(setOf("b", "c"), two.combinedIds)
        assertEquals(setOf("c"), two.combinedToggling("b"))
        // Back to all is saved as none picked, so a category added later counts too.
        assertEquals(emptySet<String>(), two.combinedToggling("a"))
    }

    private fun sender(key: String) = SenderInfo(key, listOf(key), 1, 1, Sms(0, key, "", 0), emptyList(), emptyList())

    @Test fun totalsLeaveOutTransfersOnlyWhenBothSidesAreIn() {
        val out = e("HDFCBK", "XX1", TxnType.DEBIT, 5000.0, id = 100, transferWith = 101)
        val inn = e("HDFCBK", "XX2", TxnType.CREDIT, 5000.0, id = 101, transferWith = 100)
        val spend = e("HDFCBK", "XX2", TxnType.DEBIT, 300.0)

        val both = listOf(out, inn, spend).totals()
        assertEquals(mapOf("INR" to 300.0), both.spent)
        assertEquals(emptyMap<String, Double>(), both.received)
        assertEquals(mapOf("INR" to 5000.0), both.moved)
        assertEquals(1, both.count)

        val oneSide = listOf(inn, spend).totals()
        assertEquals(mapOf("INR" to 5000.0), oneSide.received)
        assertEquals(emptyMap<String, Double>(), oneSide.moved)
    }

    @Test fun cardKeysAndLabels() {
        val list = listOf(
            e("HDFCBK", "XX1", TxnType.DEBIT),
            e("HDFCBK", "XX1", TxnType.DEBIT),
            e("ICICIB", "XX1", TxnType.DEBIT),
            e("HDFCBK", null, TxnType.CREDIT),
            e("HDFCBK", "XX7", null), // not a transaction: not a card in the picker
        )
        assertEquals(listOf("HDFCBK|XX1", "ICICIB|XX1", "HDFCBK|"), list.cardKeys())
        assertTrue(list.manySenders())
        assertFalse(list.filter { it.senderKey == "HDFCBK" }.manySenders())

        val name = { s: String, a: String -> if (s == "HDFCBK" && a == "XX1") "Regalia" else a }
        assertEquals("Regalia", cardLabel("HDFCBK|XX1", false, name))
        assertEquals("ICICIB XX1", cardLabel("ICICIB|XX1", true, name))
        assertEquals("No card named", cardLabel("HDFCBK|", false, name))
    }

    @Test fun summariesUseLatestAvailableAndSkipQuietCards() {
        // Newest first, as the inbox is.
        val all = listOf(
            e("HDFCBK", "XX1", TxnType.DEBIT, 200.0, "2026-12"),
            e("HDFCBK", "XX1", TxnType.DEBIT, 100.0, "2026-12", balance = 9000.0),
            e("HDFCBK", "XX1", TxnType.DEBIT, 50.0, "2026-11", balance = 9500.0),
            e("HDFCBK", "XX2", TxnType.DEBIT, 70.0, "2026-11", balance = 1000.0),
        )
        val dec = all.filter { yearMonth(it.sms.date) == YearMonth.parse("2026-12") }
        val lines = cardSummaries(all, dec, all.cardKeys())
        assertEquals(1, lines.size)
        assertEquals("HDFCBK|XX1", lines[0].key)
        assertEquals(mapOf("INR" to 300.0), lines[0].totals.spent)
        assertEquals(Money(9000.0, "INR"), lines[0].available)
        assertEquals(Money(1000.0, "INR"), all.latestAvailable("HDFCBK|XX2"))
        assertNull(all.latestAvailable("HDFCBK|XX3"))
        // Messages naming no card may come from any account, so no single balance is shown.
        assertNull((all + e("HDFCBK", null, TxnType.DEBIT, 10.0, balance = 500.0)).latestAvailable("HDFCBK|"))
    }

    @Test fun aLimitInRupeesStaysInRupeesAfterAForeignPurchase() {
        val e = e("ICICIB", "XX1", TxnType.DEBIT)
        val usd = e.copy(txn = Transaction(TxnType.DEBIT, 20.0, "USD", "OpenAI", "XX1", 200000.0, balanceCurrency = "INR"))
        assertEquals(Money(200000.0, "INR"), listOf(usd).latestAvailable("ICICIB|XX1"))
    }

    @Test fun rupeesAreChartedBesideABiggerNumberOfYen() {
        val inr = e("HDFCBK", "XX1", TxnType.DEBIT, 2000.0)
        val yen = e("HDFCBK", "XX1", TxnType.DEBIT).let { it.copy(txn = it.txn!!.copy(amount = 30000.0, currency = "JPY")) }
        val t = monthlySpent(listOf(inr, yen), YearMonth.parse("2026-12"), 6)
        assertEquals("INR", t.currency)
        assertTrue(t.otherCurrencies)
        assertEquals("JPY", monthlySpent(listOf(yen), YearMonth.parse("2026-12"), 6).currency)
    }

    @Test fun monthlySpentCoversTheWindow() {
        val list = listOf(
            e("HDFCBK", "XX1", TxnType.DEBIT, 100.0, "2026-12"),
            e("HDFCBK", "XX1", TxnType.DEBIT, 40.0, "2026-10"),
            e("HDFCBK", "XX1", TxnType.CREDIT, 999.0, "2026-10"),
            e("HDFCBK", "XX1", TxnType.DEBIT, 7.0, "2026-06"), // outside six months to December
        )
        val t = monthlySpent(list, YearMonth.parse("2026-12"), 6)
        assertEquals("INR", t.currency)
        assertEquals((7..12).map { YearMonth.of(2026, it) }, t.points.map { it.month })
        assertEquals(listOf(0.0, 0.0, 0.0, 40.0, 0.0, 100.0), t.points.map { it.amount })
        assertFalse(t.otherCurrencies)
    }
}

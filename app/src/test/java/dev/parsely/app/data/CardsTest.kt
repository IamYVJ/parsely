package dev.parsely.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CardsTest {

    @Test fun namesAreKeyedBySenderAndAccount() {
        val names = mapOf("HDFCBK|XX1234" to "Regalia")
        assertEquals("Regalia", Cards.nameOf(names, "HDFCBK", "XX1234"))
        assertEquals("XX1234", Cards.nameOf(names, "ICICIB", "XX1234"))
    }

    @Test fun resolveFollowsMergesAndStopsOnCycles() {
        val aliases = mapOf("HDFCBK|XX1111" to "XX2222", "HDFCBK|XX2222" to "XX3333")
        assertEquals("XX3333", Cards.resolve(aliases, "HDFCBK", "XX1111"))
        assertEquals("XX1111", Cards.resolve(aliases, "ICICIB", "XX1111"))
        val cycle = mapOf("S|A" to "B", "S|B" to "A")
        Cards.resolve(cycle, "S", "A") // returns, does not hang
    }

    @Test fun groupFoldsMergedCards() {
        val raw = listOf(AccountInfo("XX1111", 5, 4), AccountInfo("XX2222", 3, 3), AccountInfo("XX9999", 9, 1))
        val grouped = Cards.group(raw) { if (it == "XX1111") "XX2222" else it }
        assertEquals(listOf(AccountInfo("XX2222", 8, 7), AccountInfo("XX9999", 9, 1)), grouped)
    }

    @Test fun newCardsOnlyForSplitSenders() {
        val accounts = listOf(AccountInfo("XX1234", 10, 10), AccountInfo("XX5678", 4, 3), AccountInfo("XX0001", 1, 1))
        val together = mapOf("HDFCBK" to "hdfc")
        assertEquals(emptyList<String>(), Cards.newCards(together, emptySet(), "HDFCBK", accounts))

        val split = mapOf("HDFCBK" to "savings", "HDFCBK|XX1234" to "card")
        // XX5678 is neither tagged nor known; XX0001 has too few transactions to count.
        assertEquals(listOf("XX5678"), Cards.newCards(split, emptySet(), "HDFCBK", accounts))
        assertEquals(emptyList<String>(), Cards.newCards(split, setOf("HDFCBK|XX5678"), "HDFCBK", accounts))
    }

    @Test fun withSenderReplacesOnlyThatSender() {
        val map = mapOf("HDFCBK|XX1" to "a", "HDFCBK|XX2" to "b", "ICICIB|XX1" to "c")
        assertEquals(
            mapOf("ICICIB|XX1" to "c", "HDFCBK|XX3" to "d"),
            Cards.withSender(map, "HDFCBK", mapOf("XX3" to "d")),
        )
        assertEquals(mapOf("XX1" to "a", "XX2" to "b"), Cards.forSender(map, "HDFCBK"))
    }

    private val base = SenderEdit(whole = "savings", perAccount = emptyMap(), names = emptyMap(), aliases = emptyMap())

    @Test fun mergeMovesTagAndNameToTheNewCard() {
        val e = base.copy(perAccount = mapOf("XX1111" to "card"), names = mapOf("XX1111" to "Regalia"))
            .merge(from = "XX1111", into = "XX2222")
        assertEquals(mapOf("XX2222" to "card"), e.perAccount)
        assertEquals(mapOf("XX2222" to "Regalia"), e.names)
        assertEquals("XX2222", e.resolve("XX1111"))
        assertEquals(listOf("XX1111"), e.mergedInto("XX2222"))
    }

    @Test fun mergeKeepsTheNewCardsOwnTagAndName() {
        val e = base.copy(
            perAccount = mapOf("XX1111" to "old", "XX2222" to "new"),
            names = mapOf("XX1111" to "Old", "XX2222" to "New"),
        ).merge("XX1111", "XX2222")
        assertEquals(mapOf("XX2222" to "new"), e.perAccount)
        assertEquals(mapOf("XX2222" to "New"), e.names)
    }

    @Test fun mergeChainsAndSeparate() {
        val e = base.merge("XX1111", "XX2222").merge("XX2222", "XX3333")
        assertEquals("XX3333", e.resolve("XX1111"))
        assertEquals(listOf("XX1111", "XX2222"), e.mergedInto("XX3333"))
        val back = e.separate("XX2222")
        assertEquals("XX2222", back.resolve("XX2222"))
        assertEquals("XX3333", back.resolve("XX1111"))
    }

    @Test fun mergeIntoItselfDoesNothing() {
        val e = base.merge("XX1111", "XX2222")
        assertEquals(e, e.merge("XX2222", "XX1111"))
    }

    @Test fun renameBlankRemovesName() {
        val e = base.rename("XX1", "  Regalia ")
        assertEquals(mapOf("XX1" to "Regalia"), e.names)
        assertEquals(emptyMap<String, String>(), e.rename("XX1", " ").names)
    }
}

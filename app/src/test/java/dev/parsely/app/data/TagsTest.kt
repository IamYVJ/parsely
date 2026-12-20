package dev.parsely.app.data

import dev.parsely.app.parse.TransactionParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TagsTest {

    // Tags saved before cards could be split: sender key to category id only.
    private val legacy = mapOf("HSBCIN" to "hsbc", "HDFCBK" to "hdfc")

    @Test fun senderTagCoversEveryAccount() {
        assertEquals("hdfc", Tags.categoryOf(legacy, "HDFCBK", "XX1234"))
        assertEquals("hdfc", Tags.categoryOf(legacy, "HDFCBK", null))
        assertNull(Tags.categoryOf(legacy, "ICICIB", "XX1234"))
        assertFalse(Tags.isSplit(legacy, "HDFCBK"))
    }

    @Test fun accountTagWinsAndOthersFallBack() {
        val tags = Tags.withSender(legacy, "HDFCBK", "savings", mapOf("XX5678" to "card"))
        assertEquals("card", Tags.categoryOf(tags, "HDFCBK", "XX5678"))
        assertEquals("savings", Tags.categoryOf(tags, "HDFCBK", "XX1234"))
        assertEquals("savings", Tags.categoryOf(tags, "HDFCBK", null))
        assertEquals("hsbc", Tags.categoryOf(tags, "HSBCIN", "XX5678"))
        assertTrue(Tags.isSplit(tags, "HDFCBK"))
        assertTrue(Tags.senderIn(tags, "HDFCBK", "card"))
        assertTrue(Tags.senderIn(tags, "HDFCBK", "savings"))
        assertFalse(Tags.senderIn(tags, "HDFCBK", "hsbc"))
    }

    @Test fun splitWithNoSenderTagLeavesOtherMessagesUntagged() {
        val tags = Tags.withSender(emptyMap(), "HDFCBK", null, mapOf("XX5678" to "card"))
        assertEquals("card", Tags.categoryOf(tags, "HDFCBK", "XX5678"))
        assertNull(Tags.categoryOf(tags, "HDFCBK", "XX1234"))
        assertNull(Tags.categoryOf(tags, "HDFCBK", null))
        assertTrue(Tags.isTagged(tags, "HDFCBK"))
    }

    @Test fun togetherClearsAccountTags() {
        val split = Tags.withSender(legacy, "HDFCBK", "savings", mapOf("XX5678" to "card"))
        val together = Tags.withSender(split, "HDFCBK", "hdfc", emptyMap())
        assertEquals(legacy, together)
    }

    @Test fun accountTagSameAsSenderTagIsKept() {
        val tags = Tags.withSender(emptyMap(), "HDFCBK", "hdfc", mapOf("XX1234" to "hdfc"))
        assertEquals(mapOf("HDFCBK" to "hdfc", "HDFCBK|XX1234" to "hdfc"), tags)
        // So the sender still reads as split, and the card keeps its category when the rest moves.
        assertTrue(Tags.isSplit(tags, "HDFCBK"))
        val moved = Tags.withSender(tags, "HDFCBK", "other", Tags.accountTags(tags, "HDFCBK"))
        assertEquals("hdfc", Tags.categoryOf(moved, "HDFCBK", "XX1234"))
    }

    @Test fun otherSendersWithSharedPrefixAreKept() {
        val tags = mapOf("HDFCBK" to "a", "HDFCBKX" to "b", "HDFCBKX|XX1" to "c")
        val out = Tags.withSender(tags, "HDFCBK", null, emptyMap())
        assertEquals(mapOf("HDFCBKX" to "b", "HDFCBKX|XX1" to "c"), out)
    }

    @Test fun untaggingSenderRemovesEverything() {
        val split = Tags.withSender(legacy, "HDFCBK", "savings", mapOf("XX5678" to "card"))
        assertEquals(mapOf("HSBCIN" to "hsbc"), Tags.withSender(split, "HDFCBK", null, emptyMap()))
    }

    @Test fun accountOfReadsNonTransactionMessages() {
        assertEquals("XX5678", TransactionParser.accountOf("OTP 123456 for your HDFC Bank Credit Card ending 5678. Do not share."))
        assertEquals("XX1234", TransactionParser.accountOf("Your A/c XX1234 statement\nis ready."))
        assertNull(TransactionParser.accountOf("Get 10% off on your next order!"))
    }
}

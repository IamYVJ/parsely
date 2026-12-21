package dev.parsely.app.store

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.data.SenderEdit
import dev.parsely.app.data.TagStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class TagStoreUndoTest {
    private val store = TagStore(ApplicationProvider.getApplicationContext())
    private val none = SenderEdit(whole = null, perAccount = emptyMap(), names = emptyMap(), aliases = emptyMap())

    @Test fun restoringASnapshotUndoesNewCategoriesAndTags() {
        val cards = store.addCategory("Cards")
        store.saveSender("AXISBK", none.copy(whole = cards.id), listOf("XX1111"))
        val before = store.taggingSnapshot()

        val hdfc = store.addCategory("HDFC Bank")
        store.saveSender("HDFCBK", none.copy(whole = hdfc.id), listOf("XX2222"))
        store.saveSender("AXISBK", none.copy(whole = hdfc.id), emptyList())
        store.restoreTagging(before)

        assertEquals(listOf("Cards"), store.categories().map { it.name })
        assertEquals(mapOf("AXISBK" to cards.id), store.tags())
        assertEquals(setOf("AXISBK|XX1111"), store.knownCards())
    }

    @Test fun anEmptyStoreRestoresToEmpty() {
        val before = store.taggingSnapshot()
        store.saveSender("HDFCBK", none.copy(whole = store.addCategory("HDFC Bank").id), listOf("XX2222"))
        store.restoreTagging(before)
        assertTrue(store.categories().isEmpty())
        assertTrue(store.tags().isEmpty())
        assertTrue(store.knownCards().isEmpty())
    }

    @Test fun dismissalsAddUp() {
        store.dismissSuggestions(listOf("A>c1"))
        store.dismissSuggestions(listOf("B>new:HDFC Bank"))
        assertEquals(setOf("A>c1", "B>new:HDFC Bank"), store.dismissedSuggestions())
    }
}

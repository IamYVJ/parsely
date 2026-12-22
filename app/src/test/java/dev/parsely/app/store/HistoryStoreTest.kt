package dev.parsely.app.store

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.data.HistoryStore
import dev.parsely.app.data.Sms
import dev.parsely.app.data.TagStore
import dev.parsely.app.data.withSaved
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class HistoryStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val a = Sms(1, "AD-HDFCBK-S", "Rs 100 debited, it's \"₹\"", 1000)
    private val b = Sms(2, "AD-HDFCBK-S", "Rs 200 debited", 2000)

    @Test fun savedOnceAndReadBackAfterReopening() {
        HistoryStore(context).use { it.add(listOf(a, b)); it.add(listOf(b, a)) }
        HistoryStore(context).use { h ->
            val all = h.all()
            assertEquals(setOf(a.key, b.key), all.map { it.key }.toSet())
            assertEquals(2, all.size)
            assertTrue(all.all { it.id < 0 })
            assertEquals(a.body, all.first { it.date == a.date }.body)
            assertEquals(listOf(b, a), withSaved(listOf(b, a), all))
        }
    }

    @Test fun bothTimesAreKept() {
        val late = Sms(3, "AD-HDFCBK-S", "Rs 300 debited", 3000, 9000)
        HistoryStore(context).use { h ->
            h.add(listOf(late))
            assertEquals(late, h.all().single().copy(id = 3))
        }
    }

    @Test fun clearingEmptiesItAndIdsAreNotUsedAgain() {
        HistoryStore(context).use { h ->
            h.add(listOf(a))
            val first = h.all().single().id
            h.clear()
            assertTrue(h.all().isEmpty())
            h.add(listOf(b))
            assertFalse(first == h.all().single().id)
        }
    }

    @Test fun onUntilTurnedOff() {
        assertTrue(TagStore(context).keepHistory())
        TagStore(context).setKeepHistory(false)
        assertFalse(TagStore(context).keepHistory())
    }
}

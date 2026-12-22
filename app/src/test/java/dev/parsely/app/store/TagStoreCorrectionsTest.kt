package dev.parsely.app.store

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.data.Category
import dev.parsely.app.data.Correction
import dev.parsely.app.data.Label
import dev.parsely.app.data.TagStore
import dev.parsely.app.parse.TxnType
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class TagStoreCorrectionsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun correctionsAreKept() {
        val all = mapOf(
            "k1" to Correction(ignored = true),
            "k2" to Correction(type = TxnType.CREDIT, amount = 12.5),
            "k3" to Correction(amount = 900.0),
        )
        TagStore(context).setCorrections(all)
        assertEquals(all, TagStore(context).corrections())
        TagStore(context).setCorrections(emptyMap())
        assertEquals(emptyMap<String, Correction>(), TagStore(context).corrections())
    }

    /** What version 0.4.0 left on the phone, word for word: an update must read all of it. */
    @Test fun whatVersion040SavedIsStillRead() {
        context.getSharedPreferences("parsely", Context.MODE_PRIVATE).edit()
            .putString("categories", """[{"id":"c1","name":"HSBC Credit Card"}]""")
            .putString("tags", """{"HSBCIN":"c1","HDFCBK|XX5678":"c1"}""")
            .putString("card_names", """{"HDFCBK|XX5678":"Regalia"}""")
            .putString("card_aliases", """{"HDFCBK|XX1111":"XX5678"}""")
            .putString("known_cards", """["HDFCBK|XX5678"]""")
            .putString("combined", """["c1"]""")
            .putString("budgets", """{"c1":10000}""")
            .putString("dismissed_suggestions", """["AXISBK>new:Axis Bank"]""")
            .putString("labels", """[{"id":"l1","name":"Food"}]""")
            .putString("merchant_labels", """{"swiggy":"l1"}""")
            .putBoolean("app_lock", true)
            .commit()
        val s = TagStore(context)
        assertEquals(listOf(Category("c1", "HSBC Credit Card")), s.categories())
        assertEquals(mapOf("HSBCIN" to "c1", "HDFCBK|XX5678" to "c1"), s.tags())
        assertEquals(mapOf("HDFCBK|XX5678" to "Regalia"), s.cardNames())
        assertEquals(mapOf("HDFCBK|XX1111" to "XX5678"), s.aliases())
        assertEquals(setOf("HDFCBK|XX5678"), s.knownCards())
        assertEquals(setOf("c1"), s.combined())
        assertEquals(mapOf("c1" to 10000.0), s.budgets())
        assertEquals(setOf("AXISBK>new:Axis Bank"), s.dismissedSuggestions())
        assertEquals(listOf(Label("l1", "Food")), s.labels())
        assertEquals(mapOf("swiggy" to "l1"), s.merchantLabels())
        assertEquals(true, s.appLock())
        assertEquals(emptyMap<String, Correction>(), s.corrections())
    }
}

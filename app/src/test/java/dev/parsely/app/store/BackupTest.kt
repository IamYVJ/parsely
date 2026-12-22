package dev.parsely.app.store

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.data.Backup
import dev.parsely.app.data.BackupException
import dev.parsely.app.data.Correction
import dev.parsely.app.data.SenderEdit
import dev.parsely.app.data.TagStore
import dev.parsely.app.parse.TxnType
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class BackupTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val store = TagStore(context)

    private fun fill() {
        val cards = store.addCategory("Cards \"₹\"")
        val food = store.addLabel("Food")
        store.saveSender(
            "HDFCBK",
            SenderEdit(cards.id, mapOf("XX5678" to cards.id), mapOf("XX5678" to "Regalia"), mapOf("XX1111" to "XX5678")),
            listOf("XX5678"),
        )
        store.setCombined(setOf(cards.id))
        store.setBudget(cards.id, 10000.5)
        store.setMerchantLabel("swiggy", food.id)
        store.dismissSuggestions(listOf("AXISBK>new:Axis Bank"))
        store.setCorrections(mapOf("k1" to Correction(ignored = true), "k2" to Correction(type = TxnType.CREDIT, amount = 5.0)))
    }

    private fun all() = listOf(
        store.categories(), store.tags(), store.cardNames(), store.aliases(), store.knownCards(), store.combined(),
        store.budgets(), store.labels(), store.merchantLabels(), store.dismissedSuggestions(), store.corrections(),
    )

    private fun wipe() = store.restoreSetup(store.setupSnapshot().mapValues { null })

    private fun refused(text: String): String = assertThrows(BackupException::class.java) { Backup.read(text) }.message!!

    @Test fun everythingComesBack() {
        fill()
        val before = all()
        val c = Backup.read(Backup.write(store.setupSnapshot()))
        wipe()
        assertTrue(store.categories().isEmpty())
        store.restoreSetup(c.setup)
        assertEquals(before, all())
        assertEquals(listOf(1, 1, 2), listOf(c.categories, c.labels, c.corrections))
    }

    @Test fun restoringReplacesAndCanBeUndone() {
        fill()
        val text = Backup.write(store.setupSnapshot())
        wipe()
        store.addCategory("Mine")
        val mine = store.setupSnapshot()
        store.restoreSetup(Backup.read(text).setup)
        assertEquals(1, store.categories().size)
        store.restoreSetup(mine)
        assertEquals(listOf("Mine"), store.categories().map { it.name })
        assertTrue(store.labels().isEmpty())
    }

    @Test fun theAppLockIsNotPartOfIt() {
        fill()
        store.setAppLock(true)
        val text = Backup.write(store.setupSnapshot())
        assertFalse("app_lock" in text)
        store.setAppLock(false)
        store.restoreSetup(Backup.read(text).setup + ("app_lock" to "true"))
        assertFalse(store.appLock())
    }

    @Test fun aFileCutShortAnywhereIsRefused() {
        fill()
        val text = Backup.write(store.setupSnapshot())
        val before = all()
        for (n in listOf(1, 2, 3, 4)) refused(text.take(text.length * n / 5))
        refused(text.dropLast(1))
        assertEquals(before, all())
    }

    @Test fun wrongContentsAreRefused() {
        val damaged = "This backup is damaged, so nothing was changed."
        fun file(setup: String, version: Int = 1) = """{"app":"parsely","version":$version,"setup":$setup}"""
        assertEquals(damaged, refused(file("{}")))
        assertEquals(damaged, refused(file("""{"categories":[{"id":"c1"}]}""")))
        assertEquals(damaged, refused(file("""{"categories":[],"tags":["x"]}""")))
        assertEquals(damaged, refused(file("""{"categories":[{"id":"c1","name":"A"}],"budgets":{"c1":"lots"}}""")))
        assertEquals(damaged, refused(file("""{"categories":[],"corrections":{"k":{"type":"SIDEWAYS"}}}""")))
        assertEquals("This backup is from a newer version of Parsely. Update the app first.", refused(file("{}", 2)))
        for (other in listOf("", "hello", "{}", "[1]", """{"app":"other","setup":{}}""")) {
            assertEquals(other, "This isn't a Parsely backup.", refused(other))
        }
    }

    @Test fun tagsForACategoryThatIsNotThereAreLeftOut() {
        val c = Backup.read(
            """{"app":"parsely","version":1,"setup":{"categories":[{"id":"c1","name":"A"}],
               "tags":{"HDFCBK":"c1","HSBCIN":"gone"},"combined":["c1","gone"],"budgets":{"gone":5},"merchant_labels":{"uber":"gone"}}}""",
        )
        store.restoreSetup(c.setup)
        assertEquals(mapOf("HDFCBK" to "c1"), store.tags())
        assertEquals(setOf("c1"), store.combined())
        assertTrue(store.budgets().isEmpty())
        assertTrue(store.merchantLabels().isEmpty())
    }

    @Test fun throughAFile() {
        fill()
        val file = File(context.cacheDir, "backup.json").apply { writeText("x".repeat(50_000)) }
        val text = Backup.write(store.setupSnapshot())
        Backup.save(context, Uri.fromFile(file), text)
        // Nothing of the longer old file is left.
        assertEquals(text, file.readText())
        assertEquals(text, Backup.load(context, Uri.fromFile(file)))
    }
}

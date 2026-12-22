package dev.parsely.app.data

import android.content.Context
import android.net.Uri
import dev.parsely.app.parse.TxnType
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/** Why a file can't be restored, in words for the user. Nothing has been changed when this is thrown. */
class BackupException(message: String) : Exception(message)

/**
 * The backup file: everything the user set up (categories, tags, card names, budgets, labels, corrections), as
 * JSON. It holds no messages, and not the app lock, which belongs to the phone. A file is checked in full
 * before anything is restored, so a damaged one changes nothing.
 */
object Backup {
    const val VERSION = 1
    private const val MAX_BYTES = 5_000_000

    /** What a checked file holds: [setup] for [TagStore.restoreSetup], and counts to show before restoring. */
    data class Contents(val setup: Map<String, String?>, val categories: Int, val labels: Int, val corrections: Int)

    fun write(setup: Map<String, String?>, at: Instant = Instant.now()): String {
        val o = JSONObject()
        setup.forEach { (key, value) -> if (value != null) o.put(key, JSONTokener(value).nextValue()) }
        return JSONObject().put("app", "parsely").put("version", VERSION).put("made", at.toString()).put("setup", o).toString(2)
    }

    fun read(text: String): Contents {
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw BackupException(if ("parsely" in text) DAMAGED else "This isn't a Parsely backup.")
        }
        if (root.optString("app") != "parsely") throw BackupException("This isn't a Parsely backup.")
        if (root.optInt("version", 0) > VERSION) throw BackupException("This backup is from a newer version of Parsely. Update the app first.")
        try {
            return check(root.getJSONObject("setup"))
        } catch (e: JSONException) {
            throw BackupException(DAMAGED)
        } catch (e: IllegalArgumentException) {
            throw BackupException(DAMAGED)
        }
    }

    private const val DAMAGED = "This backup is damaged, so nothing was changed."

    private fun check(o: JSONObject): Contents {
        val categories = named(o.getJSONArray(TagStore.KEY_CATEGORIES))
        val labels = named(o.optJSONArray(TagStore.KEY_LABELS) ?: JSONArray())
        val corrections = o.optJSONObject(TagStore.KEY_CORRECTIONS) ?: JSONObject()
        for (k in corrections.keys()) {
            val c = corrections.getJSONObject(k)
            if (c.has("type")) TxnType.valueOf(c.getString("type"))
            if (c.has("amount")) require(c.getDouble("amount") > 0.0)
        }
        // Anything that points to a category or label the file doesn't have is left out.
        val setup = mapOf(
            TagStore.KEY_CATEGORIES to categories.second.toString(),
            TagStore.KEY_TAGS to texts(o, TagStore.KEY_TAGS) { it in categories.first },
            TagStore.KEY_KNOWN to list(o, TagStore.KEY_KNOWN) { true },
            TagStore.KEY_NAMES to texts(o, TagStore.KEY_NAMES) { true },
            TagStore.KEY_ALIASES to texts(o, TagStore.KEY_ALIASES) { true },
            TagStore.KEY_COMBINED to list(o, TagStore.KEY_COMBINED) { it in categories.first },
            TagStore.KEY_BUDGETS to budgets(o, categories.first),
            TagStore.KEY_DISMISSED to list(o, TagStore.KEY_DISMISSED) { true },
            TagStore.KEY_LABELS to labels.second.toString(),
            TagStore.KEY_MERCHANT_LABELS to texts(o, TagStore.KEY_MERCHANT_LABELS) { it in labels.first },
            TagStore.KEY_CORRECTIONS to corrections.toString(),
        )
        return Contents(setup, categories.first.size, labels.first.size, corrections.length())
    }

    /** Categories or labels: their ids, and the list with only what belongs in it. */
    private fun named(arr: JSONArray): Pair<Set<String>, JSONArray> {
        val out = JSONArray()
        val ids = LinkedHashSet<String>()
        for (i in 0 until arr.length()) {
            val id = arr.getJSONObject(i).getString("id")
            val name = arr.getJSONObject(i).getString("name")
            require(id.isNotBlank() && name.isNotBlank() && ids.add(id))
            out.put(JSONObject().put("id", id).put("name", name))
        }
        return ids to out
    }

    private fun texts(o: JSONObject, key: String, keep: (String) -> Boolean): String {
        val from = if (o.has(key)) o.getJSONObject(key) else JSONObject()
        val out = JSONObject()
        for (k in from.keys()) from.getString(k).let { if (keep(it)) out.put(k, it) }
        return out.toString()
    }

    private fun list(o: JSONObject, key: String, keep: (String) -> Boolean): String {
        val from = if (o.has(key)) o.getJSONArray(key) else JSONArray()
        return JSONArray((0 until from.length()).map { from.getString(it) }.filter(keep)).toString()
    }

    private fun budgets(o: JSONObject, ids: Set<String>): String {
        val from = if (o.has(TagStore.KEY_BUDGETS)) o.getJSONObject(TagStore.KEY_BUDGETS) else JSONObject()
        val out = JSONObject()
        for (k in from.keys()) {
            val v = from.getDouble(k)
            require(v > 0.0)
            if (k in ids) out.put(k, v)
        }
        return out.toString()
    }

    /** Writes [text] to the file the user picked. */
    @Throws(IOException::class)
    fun save(context: Context, uri: Uri, text: String) {
        // "wt" empties a file that is being replaced, so nothing of a longer old backup is left at its end.
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("no stream")
        out.use { it.write(text.toByteArray()) }
    }

    /** The text of the file the user picked. */
    @Throws(IOException::class)
    fun load(context: Context, uri: Uri): String {
        val from = context.contentResolver.openInputStream(uri) ?: throw IOException("no stream")
        from.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                if (out.size() > MAX_BYTES) throw BackupException("This isn't a Parsely backup.")
            }
            return out.toString("UTF-8")
        }
    }
}

package dev.parsely.app.data

import android.content.Context
import dev.parsely.app.parse.TxnType
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Keeps the user's categories and which sender, or which card or account of a sender,
 * belongs to which category.
 * Stored on the device only.
 */
class TagStore(context: Context) {
    private val prefs = context.getSharedPreferences("parsely", Context.MODE_PRIVATE)

    fun categories(): List<Category> {
        val arr = JSONArray(prefs.getString(KEY_CATEGORIES, "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Category(o.getString("id"), o.getString("name"))
        }
    }

    /** Tag key (a sender key, or sender and account; see [Tags]) to category id. */
    fun tags(): Map<String, String> {
        val o = JSONObject(prefs.getString(KEY_TAGS, "{}") ?: "{}")
        return o.keys().asSequence().associateWith { o.getString(it) }
    }

    fun addCategory(name: String): Category {
        val c = Category(UUID.randomUUID().toString(), name.trim())
        saveCategories(categories() + c)
        return c
    }

    fun renameCategory(id: String, name: String) {
        saveCategories(categories().map { if (it.id == id) it.copy(name = name.trim()) else it })
    }

    fun deleteCategory(id: String) {
        saveCategories(categories().filterNot { it.id == id })
        saveTags(tags().filterValues { it != id })
        setCombined(combined() - id)
        setBudget(id, null)
    }

    /** Suggestions the user said no to; see [dev.parsely.app.model.TagSuggestion.dismissKey]. */
    fun dismissedSuggestions(): Set<String> {
        val arr = JSONArray(prefs.getString(KEY_DISMISSED, "[]"))
        return (0 until arr.length()).mapTo(HashSet()) { arr.getString(it) }
    }

    fun dismissSuggestions(keys: Collection<String>) = setDismissedSuggestions(dismissedSuggestions() + keys)

    fun setDismissedSuggestions(keys: Set<String>) {
        prefs.edit().putString(KEY_DISMISSED, JSONArray(keys.sorted()).toString()).apply()
    }

    /** The categories, tags and seen cards as saved now, to put back with [restoreTagging]. */
    fun taggingSnapshot(): Map<String, String?> =
        listOf(KEY_CATEGORIES, KEY_TAGS, KEY_KNOWN).associateWith { prefs.getString(it, null) }

    /** Everything the user set up, as saved now, for a backup or to put back with [restoreSetup]. */
    fun setupSnapshot(): Map<String, String?> = SETUP.associateWith { prefs.getString(it, null) }

    fun restoreSetup(snapshot: Map<String, String?>) = restoreTagging(snapshot.filterKeys { it in SETUP })

    fun restoreTagging(snapshot: Map<String, String?>) {
        val e = prefs.edit()
        snapshot.forEach { (k, v) -> if (v == null) e.remove(k) else e.putString(k, v) }
        e.apply()
    }

    /** Whether opening the app asks for the fingerprint or screen lock; off unless the user turns it on. */
    fun appLock(): Boolean = prefs.getBoolean(KEY_APP_LOCK, false)

    fun setAppLock(on: Boolean) {
        prefs.edit().putBoolean(KEY_APP_LOCK, on).apply()
    }

    /** Whether transactions stay after their message is deleted; on unless the user turns it off. */
    fun keepHistory(): Boolean = prefs.getBoolean(KEY_KEEP_HISTORY, true)

    fun setKeepHistory(on: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_HISTORY, on).apply()
    }

    /** Category id to its monthly spending limit. */
    fun budgets(): Map<String, Double> {
        val o = JSONObject(prefs.getString(KEY_BUDGETS, "{}") ?: "{}")
        return o.keys().asSequence().associateWith { o.getDouble(it) }
    }

    /** Sets, or with null removes, the monthly limit of category [id]. */
    fun setBudget(id: String, amount: Double?) {
        val now = budgets().toMutableMap()
        if (amount == null || amount <= 0.0) now.remove(id) else now[id] = amount
        prefs.edit().putString(KEY_BUDGETS, JSONObject(now as Map<*, *>).toString()).apply()
    }

    /** Categories picked for the combined view on Home. */
    fun combined(): Set<String> {
        val arr = JSONArray(prefs.getString(KEY_COMBINED, "[]"))
        return (0 until arr.length()).map { arr.getString(it) }.toSet()
    }

    fun setCombined(ids: Set<String>) {
        prefs.edit().putString(KEY_COMBINED, JSONArray(ids.sorted()).toString()).apply()
    }

    /** Card key ("HDFCBK|XX1234") to the name the user gave it. */
    fun cardNames(): Map<String, String> = map(KEY_NAMES)

    /** Card key of a merged card to the account it was merged into. */
    fun aliases(): Map<String, String> = map(KEY_ALIASES)

    /** Card keys listed the last time their sender's tags were saved. */
    fun knownCards(): Set<String> {
        val arr = JSONArray(prefs.getString(KEY_KNOWN, "[]"))
        return (0 until arr.length()).map { arr.getString(it) }.toSet()
    }

    /** Saves everything the tag dialog changed for [senderKey]; [listed] are the cards it showed. */
    fun saveSender(senderKey: String, edit: SenderEdit, listed: Collection<String>) {
        saveTags(Tags.withSender(tags(), senderKey, edit.whole, edit.perAccount))
        putMap(KEY_NAMES, Cards.withSender(cardNames(), senderKey, edit.names))
        putMap(KEY_ALIASES, Cards.withSender(aliases(), senderKey, edit.aliases))
        val known = knownCards() + listed.map { Tags.accountKey(senderKey, it) }
        prefs.edit().putString(KEY_KNOWN, JSONArray(known.sorted()).toString()).apply()
    }

    fun labels(): List<Label> {
        val arr = JSONArray(prefs.getString(KEY_LABELS, "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Label(o.getString("id"), o.getString("name"))
        }
    }

    fun addLabel(name: String): Label {
        val l = Label(UUID.randomUUID().toString(), name.trim())
        saveLabels(labels() + l)
        return l
    }

    fun renameLabel(id: String, name: String) {
        saveLabels(labels().map { if (it.id == id) it.copy(name = name.trim()) else it })
    }

    /** Deletes label [id]; merchants that had it have none. */
    fun deleteLabel(id: String) {
        saveLabels(labels().filterNot { it.id == id })
        putMap(KEY_MERCHANT_LABELS, merchantLabels().filterValues { it != id })
    }

    /** Merchant key (see dev.parsely.app.model.Merchants) to label id. */
    fun merchantLabels(): Map<String, String> = map(KEY_MERCHANT_LABELS)

    /** Gives merchant [key] label [labelId], or with null takes its label away. */
    fun setMerchantLabel(key: String, labelId: String?) {
        val now = merchantLabels().toMutableMap()
        if (labelId == null) now.remove(key) else now[key] = labelId
        putMap(KEY_MERCHANT_LABELS, now)
    }

    /** Message key (see [Sms.key]) to what the user said about it. */
    fun corrections(): Map<String, Correction> {
        val o = JSONObject(prefs.getString(KEY_CORRECTIONS, "{}") ?: "{}")
        return o.keys().asSequence().associateWith { correctionOf(o.getJSONObject(it)) }
    }

    fun setCorrections(map: Map<String, Correction>) {
        val o = JSONObject()
        map.forEach { (key, c) ->
            o.put(key, JSONObject().apply {
                if (c.ignored) put("ignored", true)
                c.type?.let { put("type", it.name) }
                c.amount?.let { put("amount", it) }
            })
        }
        prefs.edit().putString(KEY_CORRECTIONS, o.toString()).apply()
    }

    private fun correctionOf(o: JSONObject) = Correction(
        ignored = o.optBoolean("ignored"),
        type = if (o.has("type")) TxnType.valueOf(o.getString("type")) else null,
        amount = if (o.has("amount")) o.getDouble("amount") else null,
    )

    private fun saveLabels(list: List<Label>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name)) }
        prefs.edit().putString(KEY_LABELS, arr.toString()).apply()
    }

    private fun map(key: String): Map<String, String> {
        val o = JSONObject(prefs.getString(key, "{}") ?: "{}")
        return o.keys().asSequence().associateWith { o.getString(it) }
    }

    private fun putMap(key: String, map: Map<String, String>) {
        prefs.edit().putString(key, JSONObject(map).toString()).apply()
    }

    private fun saveCategories(list: List<Category>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name)) }
        prefs.edit().putString(KEY_CATEGORIES, arr.toString()).apply()
    }

    private fun saveTags(map: Map<String, String>) {
        prefs.edit().putString(KEY_TAGS, JSONObject(map).toString()).apply()
    }

    internal companion object {
        const val KEY_CATEGORIES = "categories"
        const val KEY_TAGS = "tags"
        const val KEY_NAMES = "card_names"
        const val KEY_ALIASES = "card_aliases"
        const val KEY_KNOWN = "known_cards"
        const val KEY_COMBINED = "combined"
        const val KEY_BUDGETS = "budgets"
        const val KEY_APP_LOCK = "app_lock"
        const val KEY_KEEP_HISTORY = "keep_history"
        const val KEY_DISMISSED = "dismissed_suggestions"
        const val KEY_LABELS = "labels"
        const val KEY_MERCHANT_LABELS = "merchant_labels"
        const val KEY_CORRECTIONS = "corrections"

        /** What a backup holds: all but the app lock and the history setting, which belong to the phone. */
        val SETUP = listOf(
            KEY_CATEGORIES, KEY_TAGS, KEY_NAMES, KEY_ALIASES, KEY_KNOWN, KEY_COMBINED, KEY_BUDGETS,
            KEY_DISMISSED, KEY_LABELS, KEY_MERCHANT_LABELS, KEY_CORRECTIONS,
        )
    }
}

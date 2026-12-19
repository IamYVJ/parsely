package dev.parsely.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Category(val id: String, val name: String)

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
    }

    /** Replaces every tag of [senderKey]; see [Tags.withSender]. */
    fun setSenderTags(senderKey: String, whole: String?, accounts: Map<String, String>) {
        saveTags(Tags.withSender(tags(), senderKey, whole, accounts))
    }

    private fun saveCategories(list: List<Category>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name)) }
        prefs.edit().putString(KEY_CATEGORIES, arr.toString()).apply()
    }

    private fun saveTags(map: Map<String, String>) {
        prefs.edit().putString(KEY_TAGS, JSONObject(map).toString()).apply()
    }

    private companion object {
        const val KEY_CATEGORIES = "categories"
        const val KEY_TAGS = "tags"
    }
}

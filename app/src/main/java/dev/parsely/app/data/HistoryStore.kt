package dev.parsely.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Copies of the messages behind the user's transactions, so that deleting an SMS doesn't take its transaction
 * away. In the app's own storage: other apps can't read it, and it goes when the app is uninstalled.
 */
class HistoryStore(context: Context) : SQLiteOpenHelper(context, "history.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        // Row ids are never used again (AUTOINCREMENT), since what was read from a message is remembered by id.
        db.execSQL(
            "CREATE TABLE message (id INTEGER PRIMARY KEY AUTOINCREMENT, key TEXT NOT NULL UNIQUE, " +
                "address TEXT NOT NULL, body TEXT NOT NULL, date INTEGER NOT NULL, received INTEGER NOT NULL)",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    /** Every saved message. Their ids are negative, to stay apart from those of messages in the inbox. */
    fun all(): List<Sms> = readableDatabase.query("message", arrayOf("id", "address", "body", "date", "received"), null, null, null, null, null).use { c ->
        val out = ArrayList<Sms>(c.count)
        while (c.moveToNext()) out += Sms(-c.getLong(0), c.getString(1), c.getString(2), c.getLong(3), c.getLong(4))
        out
    }

    /** Saves [messages], leaving out those saved before. */
    fun add(messages: List<Sms>) {
        if (messages.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (m in messages) {
                val row = ContentValues().apply {
                    put("key", m.key)
                    put("address", m.address)
                    put("body", m.body)
                    put("date", m.date)
                    put("received", m.received)
                }
                db.insertWithOnConflict("message", null, row, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clear() {
        writableDatabase.delete("message", null, null)
    }
}

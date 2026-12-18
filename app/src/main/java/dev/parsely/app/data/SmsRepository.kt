package dev.parsely.app.data

import android.content.Context
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Sms(
    val id: Long,
    val address: String,
    val body: String,
    /** Time the message was received, in epoch millis. */
    val date: Long,
)

class SmsRepository(private val context: Context) {

    /** Every message in the inbox, newest first. */
    suspend fun inbox(): List<Sms> = withContext(Dispatchers.IO) {
        val out = ArrayList<Sms>()
        val cursor = context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            null,
            null,
            "${Telephony.Sms.DATE} DESC",
        ) ?: return@withContext out
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow(Telephony.Sms._ID)
            val addrCol = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyCol = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateCol = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
            while (c.moveToNext()) {
                val address = c.getString(addrCol) ?: continue
                out += Sms(
                    id = c.getLong(idCol),
                    address = address,
                    body = c.getString(bodyCol) ?: "",
                    date = c.getLong(dateCol),
                )
            }
        }
        out
    }
}

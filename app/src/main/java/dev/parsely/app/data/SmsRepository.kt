package dev.parsely.app.data

import android.content.Context
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SmsRepository(private val context: Context) {

    /** Every message in the inbox, newest first. */
    suspend fun inbox(): List<Sms> = withContext(Dispatchers.IO) {
        val out = ArrayList<Sms>()
        val cursor = context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT),
            null,
            null,
            "${Telephony.Sms.DATE} DESC",
        ) ?: return@withContext out
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow(Telephony.Sms._ID)
            val addrCol = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyCol = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateCol = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
            val sentCol = c.getColumnIndex(Telephony.Sms.DATE_SENT)
            while (c.moveToNext()) {
                val address = c.getString(addrCol) ?: continue
                val received = c.getLong(dateCol)
                val sent = if (sentCol >= 0) c.getLong(sentCol) else 0L
                out += Sms(
                    id = c.getLong(idCol),
                    address = address,
                    body = c.getString(bodyCol) ?: "",
                    date = messageTime(received, sent),
                    received = received,
                )
            }
        }
        // A message that came late belongs further down than where it was received.
        out.sortByDescending { it.date }
        out
    }
}

package dev.parsely.app.data

import dev.parsely.app.parse.SenderKey
import java.security.MessageDigest

data class Sms(
    val id: Long,
    val address: String,
    val body: String,
    /** Time the message was received, in epoch millis. */
    val date: Long,
) {
    /**
     * Tells this message apart for good, where [id] can change: a phone that gets its messages from another
     * one numbers them anew. Made from the sender, time and text, which can't be read back from it.
     */
    val key: String by lazy {
        MessageDigest.getInstance("SHA-256").digest("${SenderKey.of(address)}\n$date\n$body".toByteArray())
            .take(12).joinToString("") { "%02x".format(it) }
    }
}

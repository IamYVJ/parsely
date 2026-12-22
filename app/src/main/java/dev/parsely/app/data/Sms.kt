package dev.parsely.app.data

import dev.parsely.app.parse.SenderKey
import java.security.MessageDigest
import java.util.TimeZone
import kotlin.math.abs

data class Sms(
    val id: Long,
    val address: String,
    val body: String,
    /** The time the message counts at, in epoch millis: when it was sent if it came late; see [messageTime]. */
    val date: Long,
    /** Time the message was received, in epoch millis. */
    val received: Long = date,
) {
    /**
     * Tells this message apart for good, where [id] can change: a phone that gets its messages from another
     * one numbers them anew. Made from the sender, time and text, which can't be read back from it.
     */
    val key: String by lazy {
        MessageDigest.getInstance("SHA-256").digest("${SenderKey.of(address)}\n$received\n$body".toByteArray())
            .take(12).joinToString("") { "%02x".format(it) }
    }
}

/**
 * When a message received at [received] counts as having come: the time the network says it was [sent], if it
 * was delivered late, such as after the phone was off or without signal. The sent time is left alone when it is
 * missing, after the delivery, more than a week before it, or off by [zone]'s distance from UTC, which is how
 * networks that give their local time as UTC show up.
 */
fun messageTime(received: Long, sent: Long, zone: TimeZone = TimeZone.getDefault()): Long {
    val late = received - sent
    if (sent <= 0 || late < LATE_MILLIS || late > MAX_LATE_MILLIS) return received
    val offset = abs(zone.getOffset(received)).toLong()
    if (offset != 0L && abs(late - offset) < LATE_MILLIS) return received
    return sent
}

/** Networks' clocks differ a little, so a shorter delay than this is none. */
private const val LATE_MILLIS = 60_000L
private const val MAX_LATE_MILLIS = 7 * 24 * 60 * 60_000L

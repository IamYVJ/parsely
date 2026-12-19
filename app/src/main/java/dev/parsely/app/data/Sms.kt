package dev.parsely.app.data

data class Sms(
    val id: Long,
    val address: String,
    val body: String,
    /** Time the message was received, in epoch millis. */
    val date: Long,
)

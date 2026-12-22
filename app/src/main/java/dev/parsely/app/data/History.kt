package dev.parsely.app.data

/**
 * The messages to show, newest first: those in the inbox, and [saved] ones that are no longer there. A saved
 * message still in the inbox is the same one, by [Sms.key], and counts once.
 */
fun withSaved(inbox: List<Sms>, saved: List<Sms>): List<Sms> {
    if (saved.isEmpty()) return inbox
    // Only messages of the same moment can be the same, so few keys have to be made.
    val times = saved.mapTo(HashSet()) { it.received }
    val here = inbox.filter { it.received in times }.mapTo(HashSet()) { it.key }
    return (inbox + saved.filter { it.key !in here }).sortedByDescending { it.date }
}

/** Whether this message is only in the app's history: deleted from the phone's messages since. */
val Sms.isDeleted: Boolean get() = id < 0

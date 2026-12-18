package dev.parsely.app.parse

/**
 * Turns an SMS sender into a stable key, so one tag covers every variant of a sender.
 *
 * Indian bank headers change their operator prefix and DLT suffix ("AD-HSBCIN",
 * "VM-HSBCIN-S", "JD-HSBCIN-T" are the same sender), and phone numbers come with
 * or without the country code.
 */
object SenderKey {
    private val phoneRx = Regex("""^\+?[0-9][0-9 ()\-]{5,}$""")
    private val prefixRx = Regex("""^[A-Z0-9]{2}-""")
    private val suffixRx = Regex("""-[A-Z]$""")

    fun of(address: String): String {
        val a = address.trim().uppercase()
        if (phoneRx.matches(a)) return a.filter { it.isDigit() }.takeLast(10)
        return a.replace(prefixRx, "").replace(suffixRx, "")
    }
}

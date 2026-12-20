package dev.parsely.app.parse

/**
 * Banks by the name they use in a message and the codes in their sender keys, so
 * the parser can tell "your HSBC card" from "credited to the HDFC A/c" in an HSBC message.
 */
object Banks {
    private class Bank(val id: String, name: String, val codes: List<String>) {
        val nameRx = Regex("""(?i)(?<![a-z])(?:$name)""")
    }

    private val all = listOf(
        Bank("HDFC", "hdfc", listOf("HDFC")),
        Bank("HSBC", "hsbc", listOf("HSBC")),
        Bank("ICICI", "icici", listOf("ICICI", "ICIOTP")),
        Bank("AXIS", "axis", listOf("AXIS")),
        Bank("SBI", "sbi|state bank", listOf("SBI")),
        Bank("KOTAK", "kotak", listOf("KOTAK")),
        Bank("INDUSIND", "indusind", listOf("INDUS")),
        Bank("IDFC", "idfc", listOf("IDFC")),
        Bank("YES", "yes bank", listOf("YESB")),
        Bank("BOB", "bob|baroda", listOf("BOB", "BARODA")),
        Bank("PNB", "pnb|punjab national", listOf("PNB")),
        Bank("FEDERAL", "federal bank", listOf("FEDBNK", "FEDERAL")),
        Bank("RBL", "rbl", listOf("RBL")),
        Bank("CANARA", "canara", listOf("CANBNK", "CANARA")),
    )

    /** The bank that sends from [senderKey], or null for anyone else (a wallet, a shop, a phone). */
    fun ofSender(senderKey: String): String? {
        val k = senderKey.uppercase()
        return all.firstOrNull { b -> b.codes.any { k.contains(it) } }?.id
    }

    /** The bank named last in [text], or null. */
    fun lastNamedIn(text: String): String? =
        all.mapNotNull { b -> b.nameRx.findAll(text).lastOrNull()?.let { it.range.first to b.id } }
            .maxByOrNull { it.first }?.second
}

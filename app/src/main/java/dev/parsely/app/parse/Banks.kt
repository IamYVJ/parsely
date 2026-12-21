package dev.parsely.app.parse

/**
 * Banks by the name they use in a message and the codes in their sender keys, so
 * the parser can tell "your HSBC card" from "credited to the HDFC A/c" in an HSBC message.
 */
object Banks {
    private class Bank(val id: String, name: String, val codes: List<String>, val displayName: String) {
        val nameRx = Regex("""(?i)(?<![a-z])(?:$name)""")
    }

    private val all = listOf(
        Bank("HDFC", "hdfc", listOf("HDFC"), "HDFC Bank"),
        Bank("HSBC", "hsbc", listOf("HSBC"), "HSBC"),
        Bank("ICICI", "icici", listOf("ICICI", "ICIOTP"), "ICICI Bank"),
        Bank("AXIS", "axis", listOf("AXIS"), "Axis Bank"),
        Bank("SBI", "sbi|state bank", listOf("SBI"), "SBI"),
        Bank("KOTAK", "kotak", listOf("KOTAK"), "Kotak Bank"),
        Bank("INDUSIND", "indusind", listOf("INDUS"), "IndusInd Bank"),
        Bank("IDFC", "idfc", listOf("IDFC"), "IDFC First Bank"),
        Bank("YES", "yes bank", listOf("YESB"), "Yes Bank"),
        Bank("BOB", "bob|baroda", listOf("BOB", "BARODA"), "Bank of Baroda"),
        Bank("PNB", "pnb|punjab national", listOf("PNB"), "PNB"),
        Bank("FEDERAL", "federal bank", listOf("FEDBNK", "FEDERAL"), "Federal Bank"),
        Bank("RBL", "rbl", listOf("RBL"), "RBL Bank"),
        Bank("CANARA", "canara", listOf("CANBNK", "CANARA"), "Canara Bank"),
    )

    /** The bank that sends from [senderKey], or null for anyone else (a wallet, a shop, a phone). */
    fun ofSender(senderKey: String): String? {
        val k = senderKey.uppercase()
        return all.firstOrNull { b -> b.codes.any { k.contains(it) } }?.id
    }

    /** The bank's usual name, e.g. "HDFC Bank" for "HDFC", for naming a category after it. */
    fun displayName(id: String): String? = all.firstOrNull { it.id == id }?.displayName

    /** The words a category named after the bank would contain, e.g. "hdfc" or "baroda". */
    fun nameRegex(id: String): Regex? = all.firstOrNull { it.id == id }?.nameRx

    /** The bank named last in [text], or null. */
    fun lastNamedIn(text: String): String? =
        all.mapNotNull { b -> b.nameRx.findAll(text).lastOrNull()?.let { it.range.first to b.id } }
            .maxByOrNull { it.first }?.second
}

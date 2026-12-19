package dev.parsely.eval

/**
 * Masks an SMS by shape, so the format stays visible but the content does not.
 *
 * - Every digit becomes 9: "Rs.1,250.50" -> "Rs.9,999.99", "XX1234" -> "XX9999".
 * - Every word not on the allowlist becomes X's of the same length and case:
 *   "AMAZON PAY" -> "XXXXXX XXX", "Rahul" -> "Xxxxx". This covers names, merchants,
 *   places, UPI IDs and any text in other scripts.
 * - Words on the allowlist (banking vocabulary, the parser's own keywords, bank
 *   names, months) are kept, since the parser depends on them.
 * - Punctuation, spacing and currency symbols are kept.
 */
object Mask {

    private val keep: Set<String> = """
        inr rs usd eur gbp aed sgd us a c ac acct account accounts card cards credit debit debited credited
        spent withdrawn withdrawal purchase purchased paid sent used charged deducted txn transaction transactions
        dr cr payment payments transferred transfer transfers thank thanks using received deposited deposit refund
        refunded reversed reversal cashback avl avbl available bal balance lmt limit outstanding due total minimum
        amount amt statement generated otp one time password verification code passcode will be is has have been
        was were are declined failed unsuccessful not processed pre approved apply now congratulations loan upto
        request requested money collect ref refno reference no number ending with in on dated at to from by for
        via thru through upi imps neft rtgs pos atm vpa merchant info call sms block unblock dispute you your
        dear customer cardmember user the an and or of if this that it its please do share never anyone bank
        ltd pvt limited emi net banking mobile internet branch details visit click link app here help helpline
        toll free fraud report immediately kindly contact us our team regards wallet recharge bill bills autopay
        mandate standing instruction si nach ecs cheque chq clearing interest charges charge fee fees gst tax tds
        salary sal fd rd matured maturity premium policy insurance fund sip units nav redeemed redemption order
        id date time hrs am pm ist today yesterday new current savings sb ca od cc cash alert msg message
        updated linked registered beneficiary payee added towards against successful successfully success
        completed initiated pending hold blocked lost stolen care xx xxx xxxx via val value txnid utr rrn
        jan feb mar apr jun jul aug sep sept oct nov dec january february march
        october november december
        hdfc hdfcbk icici icicib icicit sbi sbiinb sbicrd sbiupi axis axisbk kotak kotakb hsbc hsbcin
        yesbnk idfc idfcfb indusind indbnk pnb bob baroda canara citi citibk rbl
        bandhan amex onecard paytm phonepe gpay
    """.trim().split(Regex("""\s+""")).toSet()

    private val digitRx = Regex("""\p{Nd}""")
    private val wordRx = Regex("""[\p{L}\p{M}]+""")
    private val maskedWordRx = Regex("""(?<![\p{L}\p{M}])[Xx]+(?![\p{L}\p{M}])""")
    private val maskedNumRx = Regex("""9[9,.]*""")

    /** Masks every letter and digit, allowlisted or not. For names the parser found. */
    fun all(s: String): String =
        s.map { c -> if (c.isDigit()) '9' else if (c.isUpperCase()) 'X' else if (c.isLetter()) 'x' else c }.joinToString("")

    /**
     * Masks [s]. Any occurrence of [names] (e.g. the counterparty the parser found) is
     * masked completely first, so a merchant like "YES STORE" doesn't keep "YES".
     */
    fun text(s: String, names: List<String> = emptyList()): String {
        var t = s
        for (n in names.filter { it.isNotBlank() }) t = t.replace(n, all(n), ignoreCase = true)
        val noDigits = digitRx.replace(t, "9")
        val tokens = tokenRx.findAll(noDigits).toList()
        val masked = tokens.map { maskWords(it.value) }

        // A run of capitalised tokens is usually one name ("THE NEW XXXXX LIMITED",
        // "Xxxxxx Thanks App"). If any token in it had to be masked, mask the whole run,
        // allowlisted words included, except core banking tokens the parser relies on.
        val out = masked.toMutableList()
        var i = 0
        while (i < tokens.size) {
            if (!isCapitalised(tokens[i].value)) { i++; continue }
            var j = i
            while (j < tokens.size && isCapitalised(tokens[j].value)) j++
            if ((i until j).any { masked[it] != tokens[it].value }) {
                for (k in i until j) if (core(tokens[k].value) == null) out[k] = all(tokens[k].value)
            }
            i = j
        }

        val sb = StringBuilder()
        var last = 0
        tokens.forEachIndexed { k, m ->
            sb.append(noDigits, last, m.range.first).append(out[k])
            last = m.range.last + 1
        }
        sb.append(noDigits, last, noDigits.length)
        return sb.toString()
    }

    private val tokenRx = Regex("""\S+""")

    /** Tokens never swallowed by run masking, so the parser's anchors stay readable. */
    private val coreWords = """
        inr rs usd eur gbp aed sgd avl avbl bal balance lmt limit upi neft imps rtgs ref refno a/c ac acct
        account card on at to from by via vpa info txn dr cr debited credited spent sent received
        xx xxx xxxx
    """.trim().split(Regex("""\s+""")).toSet()

    private fun core(token: String): String? {
        val w = token.trim { !it.isLetterOrDigit() && it != '/' }.lowercase()
        if (w.isEmpty() || w.all { it.isDigit() || it == ',' || it == '.' }) return w
        val letters = w.trimEnd { it.isDigit() }
        return if (w in coreWords || letters in coreWords || letters.isEmpty()) w else null
    }

    private fun isCapitalised(token: String): Boolean = token.firstOrNull { it.isLetter() }?.isUpperCase() == true

    private fun maskWords(s: String): String = wordRx.replace(s) { m ->
        val w = m.value
        if (w.lowercase() in keep) w
        else w.map { c -> if (c.isUpperCase()) 'X' else 'x' }.joinToString("")
    }

    /** Groups masked messages that differ only in the length of masked words and numbers. */
    fun template(masked: String): String =
        masked.replace(maskedWordRx, "x").replace(maskedNumRx, "9").replace(Regex("""\s+"""), " ").trim()
}

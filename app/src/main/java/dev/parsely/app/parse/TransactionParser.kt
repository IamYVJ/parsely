package dev.parsely.app.parse

enum class TxnType { DEBIT, CREDIT }

data class Transaction(
    val type: TxnType,
    val amount: Double,
    val currency: String,
    /** Merchant, place, payee or payer, when the message names one. */
    val counterparty: String?,
    /** Masked account or card, e.g. "XX1234". */
    val account: String?,
    /** Available balance or limit after the transaction, when given. */
    val balance: Double?,
    /** A credit that gives back money spent: a refund, reversal or chargeback. Never a cashback. */
    val refund: Boolean = false,
    /** Money that clears a credit card bill: coming in to the card, or going out of the account that pays it. */
    val cardPayment: Boolean = false,
    /** The payment's own number, when given: 12 digits for UPI and IMPS, or a NEFT/RTGS UTR. Both banks quote the same one. */
    val ref: String? = null,
    /** The currency of [balance]: a card's limit is in rupees after a purchase in dollars too. */
    val balanceCurrency: String = currency,
)

/**
 * Pulls credit/debit transactions out of bank and card SMS.
 *
 * It is rule based and works fully offline. Messages that are not transactions
 * (OTPs, offers, statements, reminders) return null.
 */
object TransactionParser {

    // Codes of other currencies count in capitals only, and not inside a word: "report fraud 1800..." isn't dollars.
    private const val CODES = """(?-i:(?<![A-Za-z])(?:THB|JPY|AUD|CAD|CHF|CNY|HKD|MYR|IDR|NZD|LKR|NPR|BDT|VND|KRW|PHP|TWD|SAR|QAR|OMR|KWD|BHD|ZAR|SEK|NOK|DKK))"""
    private const val CUR = """(?:INR|Rs\.?|₹|USD|US\$|\$|EUR|€|GBP|£|AED|SGD|$CODES)"""
    /** Between the currency and the number: "Rs 90", "Rs:90", "INR. 90". */
    internal const val GAP = """\s*[.:]?\s*"""
    private const val NUM = """([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""

    private val amountRx = Regex("""(?i)($CUR)$GAP$NUM""")
    private val amountAfterRx = Regex("""(?i)(?<![A-Za-z])$NUM\s*(INR|Rs\.?)(?![A-Za-z])""")

    // SBI names no currency: "A/C X1234 debited by 250.0 on date 05Dec26 trf to RAMESH". Only before a word that
    // carries the sentence on, so "credited with 500 reward points" isn't money.
    private val bareAmountRx = Regex(
        """(?i)\b(?:debited|credited)\s+(?:by|with|for)\s+$NUM(?=\s+(?:on|dated?|dt|trf|transfer|thru|through|via|ref(?:no)?|from|to|towards|at|by|and)\b|[.;]?\s*$|[.;]\s)""",
    )

    private val balanceLead = Regex(
        """(?i)(?:bal(?:ance)?|avl\.?|avbl\.?|available|lmt|limit|outstanding|due)\W{0,3}(?:[A-Za-z.]+\W{0,3}){0,3}$""",
    )

    /** Messages that never move money: sign-in codes, loan offers, requests to pay. */
    private val ignoreRx = Regex(
        """(?i)\b(otp|one[- ]time password|verification code|passcode|""" +
            """pre-?approved|apply now|loan of upto|""" +
            """request(?:ed)? (?:money|payment)|has requested|collect request)\b""",
    )

    // Advice about OTPs ("Never share your OTP or PIN with anyone") says nothing about the payment above it.
    // The code itself ("123456 is your OTP, do not share it") is still there once the advice is taken out.
    private val adviceRx = Regex(
        """(?i)\b(?:never|do not|don'?t|not|no one|nobody)\s+(?:[a-z]+\s+){0,3}(?:share|disclose|reveal|give|tell|asks?|call(?:s|ed)?)\b[^.!?;]*|""" +
            """\b(?:otp|pin|cvv|password)[a-z/, ]{0,30}\b(?:should|must)\s+(?:never|not)\s+be\s+(?:shared|disclosed|revealed)\b|""" +
            """\bsharing\s+(?:[a-z/,]+\s+){0,4}(?:otp|pin|cvv|password)\b[^.!?;]*""",
    )

    // "Call 1800... if the transaction failed", "ignore if already debited": what might be, not what happened.
    private val conditionRx = Regex("""(?i)\b(?:if|in case|incase|unless)\b[^.!?;]*""")

    private val failedRx = Regex("""(?i)\b(?:declined|failed|unsuccessful|not been processed)\b""")
    // "Rs 450 debited for a failed txn has been reversed": the money is back.
    private val failedAndReversedRx = Regex(
        """(?i)\bfailed\b.*\b(?:has|have) been (?:successfully )?(?:reversed|refunded|credited back)\b""",
    )

    private val futureRx = Regex(
        """(?i)\b(?:will|shall|would|to|may|can) be (?:auto(?:matically)?[- ]?)?(?:debited|credited|charged|deducted)\b|""" +
            """\bwill auto[- ]?debit\b""",
    )

    // Offers and mandates name amounts nobody has paid: "Convert your purchase of Rs 20,000 into EMI",
    // "Get cashback up to Rs 500", "You have set up a mandate for payment of Rs 649".
    private val convertRx = Regex("""(?i)\bconvert(?:ed|ible)?\b[^!?;]*\b(?:emis?|instal?lments?)\b""")
    private val offerRx = Regex(
        """(?i)\b(?:get|earn|enjoy|avail|win|flat|up ?to|assured)\b[^!?;]{0,50}\b(?:cashback|off|discount|vouchers?|rewards?)\b|""" +
            """\bcashback\s+(?:up ?to|on|offer)\b|""" +
            """\b(?:mandate|auto-?pay|standing instruction)\b[^!?;]{0,60}\b(?:set ?up|created|registered|approved|activated|modified|cancelled|revoked)\b|""" +
            """\b(?:set ?up|created|registered|approved|activated|modified|cancelled|revoked)\b[^!?;]{0,40}\b(?:mandate|auto-?pay|standing instruction)\b|""" +
            // "Rs.500 Off on purchase of Rs.2490", "Onion at just Rs.1 on purchase of Rs.499"
            """$CUR$GAP[0-9][0-9,]*(?:/-)?\s*off\b|""" +
            """\bon\s+(?:an?\s+|any\s+|min(?:imum)?\.?\s+)?purchases?\s+(?:of|above|over|worth)\s+$CUR""",
    )

    // A payment that has been asked for or lodged, not made: a mandate presented to the bank with the most it
    // may take ("received today for processing"), or an IPO application the exchange has noted.
    private val lodgedRx = Regex(
        """(?i)\bmandate\b[^!?;]*\breceived\b[^.!?;]*\bfor processing\b|""" +
            """\bIPO\b[^!?;]*\bapp(?:lication)?\.?\s+(?:no|number)\b[^!?;]*$CUR$GAP[0-9][0-9,.]*\s+received\b""",
    )
    // An app that pays card bills has the money, but the card doesn't yet: the bank's own message counts.
    private val passedOnRx = Regex("""(?i)\bpayment will be credited to (?:your |the )?credit card\b""")
    private val askRx = Regex(
        """(?i)\bplease\s+(?:make|complete)\s+(?:an?\s+|the\s+|your\s+)?(?:[a-z]+\s+)?payment\b(?:\s+of\s+$CUR$GAP[0-9][0-9,.]*)?""",
    )
    private val dueRx = Regex(
        """(?i)\b(?:(?:minimum|total) (?:amount )?due|is due|due (?:date|on|by)|statement (?:is|has been) generated)\b""",
    )

    // Money that has moved, so a due date or a word on the next payment beside it doesn't matter.
    private val movedRx = Regex(
        """(?i)(?<!\bbe )(?<!\bauto[- ])\b(?:debited|deducted|credited|withdrawn|spent)\s+(?:from|to|with|by|for|on|at|in|via)\b|""" +
            """\b(?:has|have) been (?:successfully )?(?:debited|deducted|credited|withdrawn)\b|""" +
            """\bthank you for using\b|\b(?:spent|sent|received)\s+(?:card|$CUR)|\bpaid\s+$CUR$GAP[0-9][0-9,.]*\s+to\b|""" +
            """\bpayment of $CUR$GAP[0-9][0-9,.]*\s+(?:(?:has been|is|was)\s+)?(?:successfully\s+)?received\b""",
    )
    // Not the dot in "Rs. 500" or "A/c no. XX1234".
    private val sentenceEnd = Regex("""(?i)(?<!\b(?:rs|inr|amt|min|no|avl|avbl|bal|dt|mr|mrs|ms|dr|ref))[.;!?]\s+""")

    // "Congratulations!" is usually an offer, but banks also use it for cashback that has landed.
    private val promoRx = Regex("""(?i)\bcongratulations\b""")
    private val landedRx = Regex("""(?i)\b(?:has been|is|was) credited\b|\bcredited to your\b""")

    private val debitWords = listOf(
        "debited", "debit of", "debit inr", "debit rs", "spent", "withdrawn", "withdrawal", "purchase",
        "paid", "sent", "used for", "used at", "charged", "deducted", "txn of", "transaction of",
        "payment of", "transferred", "thank you for using", "used on",
    )

    // "Money Transfer:" heads both sent and received alerts, so it only decides the
    // type when nothing else in the message does.
    private val moneyTransferRx = Regex("""(?i)\bmoney transfer\b""")
    private val refundRx = Regex("""(?i)\b(?:refund(?:ed)?|revers(?:al|ed)|chargeback|credited back)\b""")
    // "Refund initiated, will be credited in 5-7 days" is a notice, not money given back yet.
    // "Cashback of Rs 100 reversed" or "Rs 100 debited towards refund" takes money away.
    private val notRefundRx = Regex("""(?i)\b(?:cashback|rewards?|debited)\b""")
    private val pendingRx = Regex("""(?i)\binitiated\b|\bwill be\b|\brequest(?:ed)?\b|\bwithin\s+\d+""")
    private val creditWords = listOf(
        "credited", "credit of", "received", "deposited", "refund", "reversed", "reversal", "cashback",
    )

    // "Dr"/"Cr" only count right next to an amount ("Rs 500 Dr", "Cr. INR 500"), so a
    // doctor's name ("Dr Iyer") or a running-balance "CR" isn't read as a transaction.
    private val drCrRx = Regex("""(?i)(?:$CUR$GAP[0-9][0-9,]*(?:\.[0-9]{1,2})?\s*(dr|cr)\b|\b(dr|cr)\.?\s*$CUR$GAP[0-9])""")

    // SBI: "Your A/C XXXXX561234 has credit for BY SALARY of Rs 50,000.00", "has a debit by transfer of Rs 500.00".
    // The account before it and the amount right after are both needed, so "has credit for purchases" isn't one.
    private val hasEntryRx = Regex(
        """(?i)\b(?:a/c|acct|account)\b[^;]{0,30}?\bhas\s+(?:an?\s+)?(credit|debit)\s+(?:for|by)\s+(?:by\s+)?""" +
            """([a-z][a-z0-9&'/\- ]{0,40}?)\s+(?:of|for)\s+$CUR$GAP[0-9][0-9,]*(?:\.[0-9]{1,2})?""",
    )

    // A payment that clears a credit card bill is money coming in to the card.
    private val cardPaymentRx = Regex(
        """(?i)\bcredit card\b.*\bpayment\b.*\b(?:received|processed|successful(?:ly)?)\b|""" +
            """\bpayment\b.*\b(?:received|processed)\b.*\bcredit card\b|""" +
            """\bthank you for (?:your |the )?payment\b.*\bcredit card\b|""" +
            """\bpayment of\b.*\btowards your\b.*\bcredit card\b""",
    )

    // The same words from the bank the bill is paid from: "Your payment of Rs 500 from A/c XX1234 towards your
    // HSBC Credit Card is successful". That is money going out, unless the card says it has received it.
    private val paidFromAccountRx = Regex("""(?i)\bfrom\s+(?:your\s+)?(?:[a-z.]+\s+){0,4}(?:a/c|acct|account)\b.*\bcard\b""")
    private val paysCardRx = Regex(
        """(?i)\b(?:debited|deducted|paid|sent)\b.*\b(?:towards|for|to)\b[^.;]{0,30}\bcredit card\b""",
    )
    private val receivedRx = Regex("""(?i)\breceived\b""")

    // "Received Chq# 000012 of INR 500.00 for payment ... Paid from your A/c XX1234": the cheque came in, the money went out.
    private val chequePaidRx = Regex("""(?i)\b(?:chq|cheque)\b[^;]*\bpaid from your\b""")

    // Confirmations that money sent has arrived: "credited to beneficiary RAVI", "RAVI's beneficiary a/c has been credited".
    private val beneficiaryRx = Regex(
        """(?i)\bcredited\s+(?:in)?to\s+(?:the\s+|your\s+)?(?:beneficiary|payee|recipient)\b|""" +
            """\b(?:beneficiary|payee|recipient)\b[^.;]{0,40}\b(?:has been|is|was)\s+credited\b""",
    )
    // "credited to the HDFC A/c": the bank's name decides whose account it is.
    private val creditedToRx = Regex("""(?i)\bcredited\s+(?:in)?to\s+([^.;0-9]{0,30}?)(?:a/c|acct|account)\b""")

    // Words that end a merchant/payee name.
    private const val STOP =
        """(?=\s+(?:on|dated|ref|refno|reference|txn|using|via|avl|avbl|bal|upi|imps|neft|rtgs|for|by|with|is|has|was|thru|through|from|to|at|if|not|call|info|in|card|a/c)\b|[.,;:(]\s|[.,;:]?$|\s*\(|\s+\d{1,2}[-/]\d)"""
    private const val NAME = """([A-Za-z0-9][A-Za-z0-9&'@._*\-/ ]{1,60}?)"""
    private const val TITLE = """(?:(?:mr|mrs|ms|miss|dr|shri|smt)\.?\s+)?"""

    private val atRx = Regex("""(?i)\bat\s+$TITLE$NAME$STOP""")
    private val toRx = Regex("""(?i)\b(?:to|towards|for)\s+(?:vpa\s+|merchant\s+|beneficiary\s+)?$TITLE$NAME$STOP""")
    // "credited to the HDFC A/c XX1234 of RAVI KUMAR"
    private val holderRx = Regex("""(?i)\b(?:a/c|acct|account)\s+(?:no\.?\s+)?[x*]*\d+\s+of\s+$TITLE$NAME$STOP""")
    private val fromRx = Regex("""(?i)\b(?:from|by)(?::\s*|\s+)(?:vpa\s+)?$TITLE$NAME$STOP""")
    private val infoRx = Regex("""(?i)\binfo\s*[-:]?\s*$NAME$STOP""")
    private val semiNameRx = Regex("""(?i);\s*$NAME\s+credited""")

    // ICICI: "spent using ICICI Bank Card XX1234 on 05-Dec-26 on SWIGGY."
    private val onDateOnRx = Regex("""(?i)\bon\s+\d{1,2}[-/ ][A-Za-z0-9]{2,3}[-/ ]\d{2,4}\s+on\s+$NAME$STOP""")

    // Axis: "Spent INR 500 Axis Bank Card no. XX1234 05-12-26 14:22:01 SWIGGY Avl Limit: ..."
    private val afterTimeRx = Regex("""(?i)\b\d{1,2}:\d{2}(?::\d{2})?\s+(?:ist\s+)?$NAME$STOP""")

    // "UPI/P2A/434512345678/RAHUL KUMAR", "NEFT-HDFCN1234-ACME LTD": keep the name part.
    private val codeSegments = setOf(
        "upi", "p2a", "p2m", "neft", "imps", "rtgs", "mb", "ib", "ach", "nach", "pos", "ecom", "atm",
        "cr", "dr", "mmt", "inft", "bil", "onl", "int", "ft",
    )

    private val notAName = Regex(
        """(?i)^(your|you|the|a/?c|ac|acct|account|card|credit card|debit card|bank|beneficiary|""" +
            """[x*]+\d+(?![\w@.])|\d+(?![\w@.])|\d[\d,]*\.\d+|upi|imps|neft|rtgs|pos|internet banking|net ?banking|mobile ?banking|""" +
            """rs\.?|inr|₹|amount|avl|available|txn|transaction|ref|date|on|time|ist|help)\b""",
    )

    // "debited to HDFC Bank A/C ..." names the user's own bank, not a payee.
    private val ownBankRx = Regex("""(?i)\bbank$""")

    // A bare "ac" must start a word ("Mac 59990" is not an account); "card" need not ("BOBCARD 4321").
    private val accountRx = Regex(
        """(?i)(?:a/c|acct|account|(?<![a-z])ac|card)(?:\s*(?:no\.?|number|ending(?:\s+with|\s+in)?))?\W{0,4}([x*.]{1,12}\s?)?(\d{3,6})\b""",
    )
    private val endingRx = Regex("""(?i)ending(?:\s+with|\s+in)?\s+(\d{3,6})""")

    // "debited from HDFC Bank XX1234", with no word for account before the number. Only on the user's side of the payment.
    private val bankNumberRx = Regex(
        """(?i)\b(?:(?:debited|deducted|withdrawn|sent|paid)\s+from|(?:credited|deposited)\s+(?:to|in))\s+(?:your\s+)?""" +
            """(?:[a-z]+\s+){1,3}bank\s+[x*]+\s?(\d{3,6})\b""",
    )

    // Only the user's own UPI ID: "your VPA abc@okhdfc". "to VPA", "from VPA" and
    // "a/c linked to VPA" name the other party.
    private val ownVpaRx = Regex("""(?i)\byour\s+(?:upi\s+)?(?:vpa|upi\s+id)\s*[:\-]?\s*([a-z0-9.\-_]+@[a-z]+)\b(?!\.[a-z])""")

    private val upiRefRx = Regex("""(?i)(?:upi|imps|p2a|p2m|rrn|ref(?:erence)?(?:\s*(?:no|number|id))?)\W{0,3}(\d{12})(?!\d)""")
    // HDFC's "Info: UPI-SHOP-shop@icici-ICIC0000001-434512345678-note" puts it after the payee and the bank's code.
    private val upiInfoRefRx = Regex("""(?i)\bUPI-[^;]{1,90}?-(\d{12})(?![0-9])""")
    // A mandate's UMRN looks alike but stays the same every month.
    private val utrRx = Regex("""(?<![A-Za-z0-9])(?<!UMRN[ :]{1,2})([A-Z]{4}[A-Z0-9][0-9]{8,17})(?![A-Za-z0-9])""")

    private fun refOf(text: String): String? =
        (upiRefRx.find(text) ?: upiInfoRefRx.find(text))?.groupValues?.get(1) ?: utrRx.find(text)?.groupValues?.get(1)

    fun parse(body: String, senderKey: String? = null): Transaction? {
        val text = body.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        if (isNotice(text)) return null
        if (promoRx.containsMatchIn(text) && !landedRx.containsMatchIn(text)) return null

        val lower = text.lowercase()
        var debitAt = firstIndex(lower, debitWords)
        var creditAt = firstIndex(lower, creditWords)
        for (m in drCrRx.findAll(text)) {
            val word = (m.groups[1] ?: m.groups[2])!!.value.lowercase()
            val at = m.range.first
            if (word == "dr" && (debitAt < 0 || at < debitAt)) debitAt = at
            if (word == "cr" && (creditAt < 0 || at < creditAt)) creditAt = at
        }
        val entry = hasEntryRx.find(text)
        if (debitAt < 0 && creditAt < 0) entry?.let {
            if (it.groupValues[1].equals("debit", ignoreCase = true)) debitAt = it.range.first else creditAt = it.range.first
        }
        if (debitAt < 0 && creditAt < 0) moneyTransferRx.find(text)?.let { debitAt = it.range.first }
        if (debitAt < 0 && creditAt < 0) return null

        val cardPayment = cardPaymentRx.containsMatchIn(text) &&
            (!paidFromAccountRx.containsMatchIn(text) || receivedRx.containsMatchIn(text))
        // "Your txn of Rs 450 has been reversed": the debit words describe the purchase being undone.
        val refund = !cardPayment && refundRx.containsMatchIn(text) &&
            !pendingRx.containsMatchIn(text) &&
            (!notRefundRx.containsMatchIn(text) || failedAndReversedRx.containsMatchIn(text))
        val chequePaid = chequePaidRx.containsMatchIn(text)
        val type = when {
            chequePaid -> TxnType.DEBIT
            cardPayment || refund -> TxnType.CREDIT
            isSentAway(text, senderKey) -> TxnType.DEBIT
            creditAt < 0 -> TxnType.DEBIT
            debitAt < 0 -> TxnType.CREDIT
            // "payment of Rs X received" on a card is money coming in
            lower.contains("payment") && lower.contains("received") -> TxnType.CREDIT
            debitAt <= creditAt -> TxnType.DEBIT
            else -> TxnType.CREDIT
        }

        val paysCard = type == TxnType.DEBIT && (paysCardRx.containsMatchIn(text) ||
            (cardPaymentRx.containsMatchIn(text) && paidFromAccountRx.containsMatchIn(text)))

        val amounts = findAmounts(text)
        val txnAmount = amounts.firstOrNull { !it.isBalance } ?: return null
        if (txnAmount.value <= 0.0) return null
        val balance = amounts.firstOrNull { it.isBalance && it.start > txnAmount.start }

        return Transaction(
            type = type,
            amount = txnAmount.value,
            currency = txnAmount.currency,
            // A card bill payment or a cheque names no merchant; any "for ..." in it is boilerplate.
            counterparty = if (cardPayment || chequePaid) null
            else counterparty(text, type)?.takeUnless { paysCard && it.equals("credit", ignoreCase = true) },
            account = accountOf(text, senderKey),
            balance = balance?.value,
            refund = refund,
            cardPayment = cardPayment || paysCard,
            ref = refOf(text),
            balanceCurrency = balance?.currency ?: txnAmount.currency,
        )
    }

    /**
     * Whether the message moves no money: an OTP, a request, a declined payment, a bill, an offer, or a
     * debit still to come. Only what is said of the payment counts, not the advice banks add at the end.
     */
    private fun isNotice(text: String): Boolean {
        if (ignoreRx.containsMatchIn(text.replace(adviceRx, " "))) return true
        val said = text.replace(conditionRx, " ")
        if (passedOnRx.containsMatchIn(said)) return true
        // "The price is Rs 900. Please make a payment of Rs 100": nothing else says that money moved.
        if (askRx.containsMatchIn(said)) {
            val rest = said.replace(askRx, " ")
            if (!drCrRx.containsMatchIn(rest) && firstIndex(rest.lowercase(), debitWords + creditWords) < 0) return true
        }
        // Nothing but a condition: "If your txn of Rs 500 failed, it will be refunded".
        if (said != text && findAmounts(said).isEmpty()) return true
        if (failedRx.containsMatchIn(said) && (!failedAndReversedRx.containsMatchIn(said) || pendingRx.containsMatchIn(said))) return true

        val sentences = said.split(sentenceEnd)
        fun isLater(s: String) = futureRx.containsMatchIn(s) || convertRx.containsMatchIn(s)
        val moved = sentences.indexOfFirst { (movedRx.containsMatchIn(it) || hasEntryRx.containsMatchIn(it)) && !isLater(it) }
        val future = sentences.indexOfFirst { isLater(it) }
        // "Rs 649 deducted ... Next payment will be charged on 05-01-27" is a payment; the other way round it isn't.
        if (future >= 0 && (moved < 0 || future < moved)) return true
        // An offer under a payment ("... Get 5% cashback on your next spend") doesn't undo it.
        val offer = sentences.indexOfFirst { offerRx.containsMatchIn(it) }
        if (offer >= 0 && (moved < 0 || offer < moved)) return true
        return moved < 0 && (dueRx.containsMatchIn(said) || lodgedRx.containsMatchIn(said))
    }

    /** Whether the credit in [text] went to someone else's account, or to the user's at another bank: money out here. */
    private fun isSentAway(text: String, senderKey: String?): Boolean {
        if (beneficiaryRx.containsMatchIn(text)) return true
        val bank = senderKey?.let { Banks.ofSender(it) } ?: return false
        val named = creditedToRx.find(text)?.let { Banks.lastNamedIn(it.groupValues[1]) } ?: return false
        return named != bank
    }

    private data class Amount(val value: Double, val currency: String, val start: Int, val isBalance: Boolean)

    private fun findAmounts(text: String): List<Amount> {
        val found = mutableListOf<Amount>()
        for (m in amountRx.findAll(text)) {
            val v = m.groupValues[2].replace(",", "").toDoubleOrNull() ?: continue
            found += Amount(v, normalizeCurrency(m.groupValues[1]), m.range.first, isBalance(text, m.range.first))
        }
        for (m in amountAfterRx.findAll(text)) {
            if (found.any { m.range.first <= it.start && it.start <= m.range.last }) continue
            if (found.any { it.start <= m.range.first && m.range.first <= it.start + 20 }) continue
            val v = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: continue
            found += Amount(v, normalizeCurrency(m.groupValues[2]), m.range.first, isBalance(text, m.range.first))
        }
        if (found.none { !it.isBalance }) {
            bareAmountRx.find(text)?.let { m ->
                m.groupValues[1].replace(",", "").toDoubleOrNull()?.let { found += Amount(it, "INR", m.range.first, false) }
            }
        }
        return found.sortedBy { it.start }
    }

    private fun isBalance(text: String, start: Int): Boolean {
        val before = text.substring(maxOf(0, start - 30), start)
        return balanceLead.containsMatchIn(before)
    }

    private fun normalizeCurrency(raw: String): String = when (raw.uppercase().trimEnd('.')) {
        "INR", "RS", "₹" -> "INR"
        "USD", "US$", "$" -> "USD"
        "EUR", "€" -> "EUR"
        "GBP", "£" -> "GBP"
        else -> raw.uppercase()
    }

    private fun counterparty(text: String, type: TxnType): String? {
        hasEntryRx.find(text)?.let { m ->
            // What the entry is for, such as SALARY, unless it only says how the money came: then who sent it may follow.
            val name = clean(m.groupValues[2])?.takeIf { it.lowercase() !in Refunds.generic }
            return name ?: counterparty(text.substring(m.range.last + 1), type)
        }
        val order = when (type) {
            TxnType.DEBIT -> listOf(holderRx, atRx, onDateOnRx, semiNameRx, toRx, infoRx, afterTimeRx)
            TxnType.CREDIT -> listOf(fromRx, infoRx, atRx, semiNameRx, afterTimeRx)
        }
        for (rx in order) {
            for (m in rx.findAll(text)) {
                val name = clean(m.groupValues[1]) ?: continue
                return name
            }
        }
        return null
    }

    private fun clean(raw: String): String? {
        val s = stripCodes(raw.trim()).trim().trim('.', ',', '-', '*', ' ')
        if (s.length < 2) return null
        if (notAName.containsMatchIn(s)) return null
        if (ownBankRx.containsMatchIn(s)) return null
        if (s.all { it.isDigit() || it == ' ' || it == '/' || it == '-' }) return null
        return s.take(40)
    }

    /**
     * For narrations like "UPI/P2A/434512345678/RAHUL KUMAR" or "NEFT-HDFCN1234-ACME LTD",
     * returns the last part that reads like a name. Other text is returned as is.
     */
    private fun stripCodes(s: String): String {
        val parts = s.split('/', '-').map { it.trim() }
        if (parts.size < 2 || parts.first().lowercase() !in codeSegments) return s
        return parts.lastOrNull { p ->
            p.count { it.isLetter() } >= 2 && p.lowercase() !in codeSegments && !p.any { it.isDigit() }
        } ?: ""
    }

    /**
     * The masked account or card a message is about, e.g. "XX1234", for any message.
     * Failing that, the user's own UPI ID when the message names it, e.g. "abc@okhdfc".
     */
    /**
     * The user's card or account named in [body]. With [senderKey] from a bank, a number
     * right after another bank's name is skipped: in "your NEFT ... credited to the HDFC A/c
     * XX1234" from HSBC, that account is the payee's.
     */
    fun accountOf(body: String, senderKey: String? = null): String? {
        val text = body.replace('\n', ' ').replace(Regex("\\s+"), " ")
        val bank = senderKey?.let { Banks.ofSender(it) }
        fun isOthers(start: Int): Boolean {
            if (bank == null) return false
            val named = Banks.lastNamedIn(text.substring(maxOf(0, start - OTHER_BANK_WINDOW), start)) ?: return false
            return named != bank
        }
        accountRx.findAll(text).firstOrNull { !isOthers(it.range.first) }
            ?.let { return "XX" + it.groupValues[2].takeLast(4) }
        endingRx.findAll(text).firstOrNull { !isOthers(it.range.first) }
            ?.let { return "XX" + it.groupValues[1].takeLast(4) }
        bankNumberRx.findAll(text).firstOrNull { !isOthers(it.groups[1]!!.range.first) }
            ?.let { return "XX" + it.groupValues[1].takeLast(4) }
        ownVpaRx.find(text)?.let { return it.groupValues[1].lowercase() }
        return null
    }

    // How far before a card or account number to look for a bank's name ("the HDFC Bank ").
    private const val OTHER_BANK_WINDOW = 20

    private fun firstIndex(lower: String, words: List<String>): Int {
        var best = -1
        for (w in words) {
            val i = Regex("""(?<![a-z])${Regex.escape(w)}""").find(lower)?.range?.first ?: continue
            if (best < 0 || i < best) best = i
        }
        return best
    }
}

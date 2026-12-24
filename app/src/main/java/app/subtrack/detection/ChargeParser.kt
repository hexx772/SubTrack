package app.subtrack.detection

import app.subtrack.domain.catalog.KnownService
import app.subtrack.domain.catalog.ServiceCatalog
import app.subtrack.domain.model.TxType

/** Result of parsing a payment notification / receipt text. Pure data, no Android types. */
data class ParsedCharge(
    val amount: Double?,
    val currency: String?,
    val merchant: String?,
    val service: KnownService?,
    val isLikelySubscription: Boolean,
    val confidence: Float,
)

/**
 * Heuristic parser for bank push texts, SMS and store receipts (RU + EN).
 * Pure Kotlin: no Android dependencies, safe to unit test on the JVM.
 */
object ChargeParser {

    /**
     * @param lenient when true (user explicitly shared the text) the "must look like a charge"
     *   requirement is dropped; refunds, incoming money and one-time codes still return null.
     */
    fun parse(text: String, title: String? = null, lenient: Boolean = false): ParsedCharge? {
        val body = normalize(text)
        val head = title?.let { normalize(it) }.orEmpty()
        val full = if (head.isBlank()) body else head + "\n" + body
        if (full.isBlank()) return null
        val lower = fold(full)

        if (OTP.containsMatchIn(lower)) return null
        if (!lenient && PromoFilter.isAdvertising(full)) return null
        if (STRONG_INCOME.containsMatchIn(lower) || hasAny(lower, FAILURE_WORDS)) return null
        val chargeContext = hasAny(lower, CHARGE_WORDS)
        if (!chargeContext && hasAny(lower, WEAK_INCOME_WORDS)) return null

        val subscriptionWords = hasAny(lower, SUBSCRIPTION_WORDS)
        val aggregator = AGGREGATOR.containsMatchIn(lower)
        val money = extractAmount(full, lower)
        val service = detectService(body, head, lower, subscriptionWords)

        if (money == null && service == null && !subscriptionWords) return null
        if (!lenient && !chargeContext && !subscriptionWords && service == null) return null

        val merchant = extractMerchant(body)
        val likely = service != null || subscriptionWords || aggregator

        var confidence = 0.1f
        if (money != null) confidence += 0.3f
        if (chargeContext) confidence += 0.2f
        if (service != null) confidence += 0.2f
        if (subscriptionWords) confidence += 0.1f
        if (aggregator) confidence += 0.1f
        if (merchant != null) confidence += 0.1f

        return ParsedCharge(
            amount = money?.first,
            currency = money?.second,
            merchant = merchant,
            service = service,
            isLikelySubscription = likely,
            confidence = confidence.coerceIn(0f, 1f),
        )
    }

    /** True when [text] contains a charge / payment keyword (used as a cheap pre-filter). */
    fun looksLikeCharge(text: String): Boolean = hasAny(fold(normalize(text)), CHARGE_WORDS)

    /** True when [text] contains subscription / renewal wording. */
    fun hasSubscriptionWords(text: String): Boolean = hasAny(fold(normalize(text)), SUBSCRIPTION_WORDS)

    // ---------------------------------------------------------------- text helpers

    private const val NEWLINE = '\u000A'

    private val SPACES = Regex("[\\u00A0\\u202F\\u2009\\u2007\\u2008\\u200A]")

    private fun normalize(s: String): String = s.replace(SPACES, " ").replace("…", ". ").trim()

    internal fun fold(s: String): String = PromoFilter.fold(s)

    private fun hasAny(text: String, words: List<String>): Boolean = words.any { it in text }

    // ---------------------------------------------------------------- keyword tables (folded: lowercase, ё -> е)

    private val CHARGE_WORDS = listOf(
        "списан", "списал", "оплат", "оплачен", "покупк", "платеж", "автоплат", "подписк",
        "продлен", "продлева", "charged", "payment", "paid", "purchase", "subscription",
        "renew", "billed", "billing", "debited", "receipt", "spent",
    )

    private val SUBSCRIPTION_WORDS = listOf(
        "подписк", "продлен", "продлева", "автоплат", "автопродл", "subscription", "renew",
        "recurring", "membership", "autopay", "auto-pay",
    )

    private val STRONG_INCOME = Regex(
        """(?<![\p{L}])(?:зачислен\S*|пополнен\S*|возврат\S*|поступлен\S*|поступил\S*|перевод от|refund\S*|credited|incoming|входящ\S*|money back|deposit\S*|received(?! your))""",
    )

    private val WEAK_INCOME_WORDS = listOf(
        "кэшбэк", "кешбэк", "кэшбек", "cashback", "cash back", "начислен", "бонус", "баллы", "баллов", "bonus",
    )

    private val FAILURE_WORDS = listOf(
        "отклонен", "declined", "недостаточно средств", "insufficient", "payment failed", "не удалось", "failed",
    )

    private val OTP = Regex(
        """(?<![\p{L}])(?:otp|код подтвержден\S*|код\s*[:\-]?\s*\d{4,8}|code\s*[:\-]?\s*\d{4,8}|пароль|password|one-time|одноразов\S*|никому не \S+|verification code|security code|confirmation code)""",
    )

    private val AGGREGATOR = Regex("""google\s*\*|apple\.com/bill|itunes\.com/bill""")

    private val BALANCE_WORDS = listOf(
        "баланс", "доступно", "остаток", "остатк", "balance", "available", "avail.", "ост.",
        "лимит", "limit", "комисс", "залиш", "калдык", "qoldiq", "balans", "qalıq", "bakiye", "кэшбэк", "кешбэк", "cashback", "бонус",
    )

    /** Generic ecosystem / bank names that must not count as a subscription without a hint. */
    private val AMBIGUOUS_SERVICES = setOf(
        "tinkoff_pro", "mts_premium", "vk_combo", "ozon_premium", "wb_club", "megamarket",
        "yandex_go", "telegram_premium",
    )

    private val AMBIGUOUS_MARKERS = Regex(
        """(?<![\p{L}])(?:premium|премиум|pro|plus|плюс|прайм|prime|club|клуб|combo|комбо|подписк\S*|subscription|продлен\S*|renew\S*|ежемесячн\S*|monthly)(?![\p{L}])""",
    )

    private fun detectService(body: String, head: String, lower: String, subscriptionWords: Boolean): KnownService? {
        val match = ServiceCatalog.matchText(body)
            ?: (if (head.isNotBlank()) ServiceCatalog.matchText(head) else null)
            ?: return null
        if (match.key in AMBIGUOUS_SERVICES && !(subscriptionWords || AMBIGUOUS_MARKERS.containsMatchIn(lower))) return null
        return match
    }

    // ---------------------------------------------------------------- amounts

    private const val SYMBOLS = "[₽\$€£₸₴₺₹¥₾֏₼]"
    private const val ISO_CODES =
        "(?<![\\p{L}\\p{N}])(?:RUB|RUR|USD|EUR|GBP|KZT|UAH|BYN|TRY|INR|JPY|CNY|GEL|AMD|UZS|KGS|PLN|AZN|AED|CHF|CAD|AUD|BRL|KRW|RMB)(?![\\p{L}\\p{N}])"
    private const val BR_WORD = "(?<![\\p{L}\\p{N}])(?:br|zł|zl|tl)(?![\\p{L}\\p{N}])"
    private const val RU_WORDS =
        "(?<![\\p{L}\\p{N}])(?:руб[а-я]*\\.?|р\\.?|тг\\.?|тенге|грн\\.?|гривн[а-я]*|сум|сўм|so['ʻ’]m|сом|som|юан[а-я]*|манат|manat|man\\.|драм|դրամ|դր\\.?|лари|ლარი)(?![\\p{L}\\p{N}])"
    private const val NUM =
        "(?<![\\d:])(?<!\\d[.,])(?:\\d{1,3}(?:\\.\\d{3})+(?:,\\d{1,2})?(?![.,]?\\d)|\\d{1,3}(?: \\d{3})+(?:[.,]\\d{1,2})?|\\d{1,3}(?:,\\d{3})+(?:\\.\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)(?!\\d)"

    private val PREFIX_FORM = Regex("($SYMBOLS|$ISO_CODES|$BR_WORD)\\s?($NUM)", RegexOption.IGNORE_CASE)
    // A suffix unit may be glued to the number ("299р"), so the "no letter/digit before" guard is dropped here.
    private const val NO_LOOKBEHIND = "(?<![\\p{L}\\p{N}])"
    private val SUFFIX_UNITS = "$SYMBOLS|$ISO_CODES|$BR_WORD|$RU_WORDS".replace(NO_LOOKBEHIND, "")
    private val SUFFIX_FORM = Regex("($NUM)\\s?($SUFFIX_UNITS)", RegexOption.IGNORE_CASE)
    private val THOUSANDS_COMMA = Regex("""\d{1,3}(,\d{3})+""")
    private val THOUSANDS_DOT = Regex("""\d{1,3}(\.\d{3})+(,\d{1,2})?""")

    /** A number as banks print it: unlike [parseNumber], "1.500" is one thousand five hundred. */
    private fun parseMoney(raw: String): Double? =
        parseNumber(if (THOUSANDS_DOT.matches(raw)) raw.replace(".", "") else raw)

    private data class Candidate(val start: Int, val end: Int, val amount: Double, val currency: String)

    private fun extractAmount(full: String, lower: String): Pair<Double, String>? =
        extractAmountPos(full, lower, BALANCE_WORDS)?.let { it.amount to it.currency }

    private fun extractAmountPos(full: String, lower: String, balanceWords: List<String>): Candidate? {
        val candidates = ArrayList<Candidate>()
        for (m in PREFIX_FORM.findAll(full)) {
            val currency = currencyCode(m.groupValues[1], lower) ?: continue
            val amount = parseMoney(m.groupValues[2]) ?: continue
            candidates += Candidate(m.range.first, m.range.last + 1, amount, currency)
        }
        for (m in SUFFIX_FORM.findAll(full)) {
            val currency = currencyCode(m.groupValues[2], lower) ?: continue
            val amount = parseMoney(m.groupValues[1]) ?: continue
            candidates += Candidate(m.range.first, m.range.last + 1, amount, currency)
        }
        candidates.sortBy { it.start }

        var previousEnd = 0
        for (c in candidates) {
            if (c.start < previousEnd) continue // overlaps an earlier candidate
            val windowStart = maxOf(previousEnd, c.start - 30)
            var context = fold(full.substring(windowStart, c.start))
            val cut = maxOf(context.lastIndexOf('\n'), context.lastIndexOf(". "), context.lastIndexOf(';'))
            if (cut >= 0) context = context.substring(cut + 1)
            previousEnd = c.end
            if (hasAny(context, balanceWords)) continue
            return c
        }
        return null
    }

    internal fun parseNumber(raw: String): Double? {
        val s = raw.replace(" ", "")
        val hasDot = '.' in s
        val hasComma = ',' in s
        val normalized = when {
            hasDot && hasComma ->
                if (s.lastIndexOf('.') > s.lastIndexOf(',')) s.replace(",", "")
                else s.replace(".", "").replace(',', '.')
            hasComma ->
                if (THOUSANDS_COMMA.matches(s)) s.replace(",", "") else s.replace(',', '.')
            else -> s
        }
        return normalized.toDoubleOrNull()?.takeIf { it > 0.0 }
    }

    internal fun currencyCode(token: String, lower: String): String? {
        val t = token.trim().trimEnd('.').lowercase()
        return when {
            t == "₽" || t.startsWith("руб") || t == "р" || t == "rub" || t == "rur" -> "RUB"
            t == "$" -> "USD"
            t == "€" -> "EUR"
            t == "£" -> "GBP"
            t == "₸" || t == "тг" || t == "тенге" -> "KZT"
            t == "₴" || t == "грн" || t.startsWith("гривн") -> "UAH"
            t == "br" -> "BYN"
            t == "₼" || t == "man" || t == "manat" || t == "манат" -> "AZN"
            t == "tl" -> "TRY"
            t == "сўм" || (t.startsWith("so") && t.endsWith("m") && t.length == 4) -> "UZS"
            t == "som" -> "KGS"
            t == "драм" || t == "դրամ" || t == "դր" -> "AMD"
            t == "лари" || t == "ლარი" -> "GEL"
            t == "₺" -> "TRY"
            t == "₹" -> "INR"
            t == "¥" -> if ("cny" in lower || "юан" in lower || "rmb" in lower) "CNY" else "JPY"
            t == "₾" -> "GEL"
            t == "֏" -> "AMD"
            t == "zł" || t == "zl" -> "PLN"
            t == "сум" -> "UZS"
            t == "сом" -> "KGS"
            t.startsWith("юан") || t == "rmb" -> "CNY"
            t.length == 3 && t.all { it.isLetter() } -> t.uppercase()
            else -> null
        }
    }

    // ---------------------------------------------------------------- merchant

    private val GOOGLE_AGGREGATOR = Regex(
        """GOOGLE\s?\*\s?([\p{L}\d+.\-]+(?: [\p{L}]+)?)""",
        RegexOption.IGNORE_CASE,
    )
    private val UPPER_TOKEN = Regex("""(?<![\p{L}\p{N}*])[A-Z][A-Z0-9*./\-]{2,}(?![\p{L}])""")
    private val CONTEXT = Regex(
        """(?<![\p{L}\p{N}])(?:в|at|to|merchant|магазин|мерчант)(?![\p{L}\p{N}])[:\s]+([^\n.,;!?()]{2,60})""",
        RegexOption.IGNORE_CASE,
    )
    private val SUBSCRIPTION_TARGET = Regex(
        """(?:подписк\S*\s+(?:на|в)|subscription\s+(?:to|for))\s+([^\n.,;!?()]{2,60})""",
        RegexOption.IGNORE_CASE,
    )
    private val TAIL_CUT = Regex(
        """\s+(?:for|on|via|using|card|ending|with|по|на|с|карт\S*|баланс\S*|доступно|остаток|продлен\S*|renew\S*|was|has|is|will|оформлен\S*|истека\S*|отмен\S*)(?![\p{L}])|\s+(?=[\d$€£₽₸₴₺₹¥])""",
        RegexOption.IGNORE_CASE,
    )
    private val NOT_A_MERCHANT = setOf(
        "RUB", "USD", "EUR", "GBP", "KZT", "UAH", "BYN", "TRY", "INR", "JPY", "CNY", "GEL", "AMD", "UZS", "KGS",
        "PLN", "AED", "AZN", "MAN", "SOM", "VISA", "MIR", "MASTERCARD", "MC", "SMS", "ATM", "OTP", "MCC", "NFC", "SBERBANK",
        "TINKOFF", "ALFA", "VTB", "KASPI", "RAIFFEISEN",
    )
    private val CODE_LIKE = Regex("""^[A-Z0-9*\-]*\d[A-Z0-9*\-]*$""")

    private fun extractMerchant(body: String): String? {
        GOOGLE_AGGREGATOR.find(body)?.let { m ->
            cleanMerchant(cutTail(m.groupValues[1]))?.let { return it }
        }

        val tokens = UPPER_TOKEN.findAll(body).map { it.value }.filter { isMerchantToken(it) }.toList()
        tokens.firstOrNull { t -> t.trim('.', '*', '/', '-').any { it == '*' || it == '.' || it == '/' } }
            ?.let { t -> cleanMerchant(t)?.let { return it } }

        for (m in CONTEXT.findAll(body)) {
            val candidate = cleanMerchant(cutTail(m.groupValues[1])) ?: continue
            if (candidate.first().isLetter()) return candidate
        }

        tokens.firstOrNull()?.let { t -> cleanMerchant(t)?.let { return it } }

        SUBSCRIPTION_TARGET.find(body)?.let { m ->
            cleanMerchant(cutTail(m.groupValues[1]))?.let { return it }
        }
        return null
    }

    private fun isMerchantToken(token: String): Boolean {
        val letters = token.filter { it.isLetter() }
        return letters.length >= 3 && letters !in NOT_A_MERCHANT
    }

    private fun cutTail(s: String): String {
        val m = TAIL_CUT.find(s) ?: return s
        return s.substring(0, m.range.first)
    }

    private fun cleanMerchant(raw: String): String? {
        val trimChars = charArrayOf(' ', '.', ',', ';', ':', '!', '?', '(', ')', '[', ']', '"', '\'', '«', '»', '*', '-', '/')
        var s = raw.trim(*trimChars)
        val parts = s.split(' ').filter { it.isNotBlank() }
        if (parts.size > 1) {
            val kept = parts.dropLastWhile { CODE_LIKE.matches(it) }
            if (kept.isNotEmpty()) s = kept.joinToString(" ")
        }
        s = s.replace(Regex("\\s+"), " ").trim(*trimChars)
        if (s.length < 2 || s.none { it.isLetter() }) return null
        if (s.length > 40) s = s.take(40).trim()
        val letters = s.filter { it.isLetter() }
        if (letters.length > 1 && letters.none { it.isLowerCase() }) {
            s = s.split(' ', '*').filter { it.isNotEmpty() }
                .joinToString(" ") { w -> w.lowercase().replaceFirstChar { c -> c.uppercase() } }
        }
        return s
    }

    // ================================================================ spending: transactions (v2)

    /**
     * Parses a bank / wallet / SMS notification into an executed money movement (expense or income).
     * Returns null for one-time codes, declined / failed / upcoming operations, internal transfers, ads and
     * balance-only messages. Independent from [parse] (which stays focused on subscriptions).
     */
    fun parseTransaction(text: String, title: String? = null, externalSignal: Boolean = false): ParsedTransaction? {
        val body = normalize(text)
        val head = title?.let { normalize(it) }.orEmpty()
        val full = if (head.isBlank()) body else head + "\n" + body
        if (full.isBlank()) return null
        val lower = fold(full)

        if (OTP.containsMatchIn(lower)) return null
        if (hasAny(lower, TX_IGNORE_WORDS)) return null
        if (PromoFilter.isHardPromo(full)) return null
        if (TX_AD.containsMatchIn(lower) && !PromoFilter.hasStrongContext(full, lower)) return null

        val op = findOperation(lower) ?: return null
        val money = extractAmountPos(full, lower, TX_BALANCE_WORDS) ?: return null
        if (PromoFilter.amountIsBound(full, money.start)) return null

        val rawMerchant = extractTxMerchant(full, money, op.type)
        val opEnd = lower.indexOf(op.text).let { if (it < 0) -1 else it + op.text.length }
        val compact = opEnd >= 0 && money.start - opEnd in 0..12
        if (!PromoFilter.hasOperationSignal(full, lower, rawMerchant != null, compact, externalSignal)) return null
        val subscriptionHint = hasAny(lower, SUBSCRIPTION_WORDS) || AMBIGUOUS_MARKERS.containsMatchIn(lower)
        val service = rawMerchant?.let { m ->
            ServiceCatalog.matchText(m)?.takeIf { it.key !in AMBIGUOUS_SERVICES || subscriptionHint }
        }

        var merchant = rawMerchant?.let { cleanTxMerchant(it) }
        val cyrillic = lower.any { it in 'а'..'я' }
        val transfer = op.text.contains("перевод") || op.text.contains("transfer")
        if (transfer && cyrillic) {
            merchant = when {
                merchant != null && op.type == TxType.INCOME -> "Перевод от $merchant"
                merchant != null -> "Перевод $merchant"
                op.type == TxType.INCOME -> "Входящий перевод"
                else -> "Перевод"
            }
        } else if (merchant == null && op.type == TxType.INCOME) {
            merchant = incomeLabel(lower, cyrillic)
        }
        return ParsedTransaction(op.type, money.amount, money.currency, merchant, service)
    }

    /** Any amount with a currency, balances included. */
    fun hasMoney(text: String): Boolean {
        val full = normalize(text)
        return extractAmountPos(full, fold(full), emptyList()) != null
    }

    /** A one-time code. */
    fun isCode(text: String): Boolean = OTP.containsMatchIn(fold(normalize(text)))

    /** Declined, upcoming or internal operation. */
    fun isIgnoredOperation(text: String): Boolean = hasAny(fold(normalize(text)), TX_IGNORE_WORDS)

    // ---- bare "amount + merchant" (trusted bank apps only)

    private val NOT_BARE = Regex(
        """(?<![\p{L}])(?:за|от|до|на|всего|только|цена|стоимост\S*|скидк\S*|заказ\S*|долг\S*|задолж\S*|по|без|сч[её]т\S*|движени\S*|операци\S*|ваш\S*|минимальн\S*|тариф\S*|пакет\S*|балл\S*|курс\S*|лимит\S*|кредит\S*|from|only|for|off|price|order|limit)(?![\p{L}])""",
    )

    private val BARE_NOISE = Regex(
        """(?iu)(?<![\p{L}])(?:с|со|по|with|from|using)\s+(?:карт\p{L}*|card)(?:[ \t]+[\p{L}\p{N}]+){0,3}[ \t]*[*•·]+[ \t]?\d{2,4}|(?<![\p{L}])(?:с|со)\s+карт\p{L}*[^\n]{0,30}$|(?<![\p{L}])(?:по\s+)?(?:карт\p{L}*|card|visa|mir|mc|mastercard|мир)?\s*[*•·]+\s?\d{2,4}|(?<![\p{L}])(?:with|карт\p{L}*|card)\s+(?:visa|mir|mastercard)?|(?<!\d)\d{1,2}:\d{2}(?::\d{2})?|\d{2}\.\d{2}(?:\.\d{2,4})?|(?<![\p{L}])(?:with|visa|mastercard)(?![\p{L}])""",
    )

    /**
     * A message that is only an amount and who it went to ("−1 500 ₸" under the title "Magnum"), with no operation
     * word. Only for sources the app trusts: a sign or a merchant is required, anything sentence-like is rejected.
     */
    fun parseBare(fields: NotificationFields): ParsedTransaction? {
        val title = fields.title?.let { normalize(it) }.orEmpty()
        val all = fields.candidates().joinToString("\n") { normalize(it) }
        if (all.isBlank() || all.length > 160 || '?' in all) return null
        val lower = fold(all)
        if (OTP.containsMatchIn(lower) || hasAny(lower, TX_IGNORE_WORDS) || PromoFilter.isHardPromo(all)) return null
        if (TX_AD.containsMatchIn(lower) || NOT_BARE.containsMatchIn(lower) || findOperation(lower) != null) return null

        var found: Pair<String, Candidate>? = null
        for (field in fields.candidates().map { normalize(it) }) {
            val money = extractAmountPos(field, fold(field), TX_BALANCE_WORDS) ?: continue
            val previous = found
            if (previous == null) found = field to money
            else if (money.amount != previous.second.amount) return null
        }
        val (field, money) = found ?: return null
        val rest = field.substring(money.end)
        if (extractAmountPos(rest, fold(rest), TX_BALANCE_WORDS) != null) return null

        var before = field.substring(0, money.start).trimEnd()
        val sign = before.lastOrNull()?.takeIf { it == '+' || it == '-' || it == '−' || it == '–' }
        if (sign != null) before = before.dropLast(1)

        var merchant: String? = null
        var words = 0 // text on both sides of the amount is a sentence, not a name
        for (part in listOf(before, rest)) {
            var p = BALANCE_CUT.find(part)?.let { part.substring(0, it.range.first) } ?: part
            p = BARE_NOISE.replace(p, " ").trim(' ', '.', ',', ';', ':', '|', '·', '•', '-', '–', '—', '\n')
            if (p.isEmpty()) continue
            if (p.length > 40 || p.split(' ', '\n').count { it.isNotBlank() } > 4) return null
            if (++words > 1) return null
            if (merchant == null) merchant = segmentToMerchant(p)?.let { cleanTxMerchant(it) }
        }
        // A shop name in the title may carry a number ("Magnum №5").
        if (merchant == null && title != field) {
            merchant = merchantFromField(title)
                ?: merchantFromField(title.split(' ').filterNot { w -> w.any { it.isDigit() } }.joinToString(" "))
        }
        if (merchant == null && sign == null) return null
        val type = if (sign == '+') TxType.INCOME else TxType.EXPENSE
        val service = merchant?.let { ServiceCatalog.matchText(it)?.takeIf { s -> s.key !in AMBIGUOUS_SERVICES } }
        return ParsedTransaction(type, money.amount, money.currency, merchant, service)
    }

    // ---- v3: amount recovery helpers

    /**
     * An operation without any amount. [purchase] is true for a clear purchase / charge (EXPENSE with purchase words);
     * only those may be stored without an amount. [merchant] may be null (look in other fields).
     */
    data class Amountless(val type: TxType, val purchase: Boolean, val merchant: String?, val service: KnownService?)

    /**
     * Recognizes an operation text that carries no amount at all ("Покупка в Перекресток", "Оплата в Магнит.
     * Доступно 9 120р"): the same rejections as [parseTransaction]; the text must not contain a (non-balance) amount.
     */
    fun parseAmountless(text: String, title: String? = null, externalSignal: Boolean = false): Amountless? {
        val body = normalize(text)
        val head = title?.let { normalize(it) }.orEmpty()
        val full = if (head.isBlank()) body else head + NEWLINE + body
        if (full.isBlank()) return null
        val lower = fold(full)
        if (OTP.containsMatchIn(lower)) return null
        if (hasAny(lower, TX_IGNORE_WORDS)) return null
        if (PromoFilter.isHardPromo(full)) return null
        if (TX_AD.containsMatchIn(lower) && !PromoFilter.hasStrongContext(full, lower)) return null
        val op = findOperation(lower) ?: return null
        if (extractAmountPos(full, lower, TX_BALANCE_WORDS) != null) return null
        val opStart = lower.indexOf(op.text).coerceAtLeast(0)
        val merchantRaw = extractMerchantAfter(full, opStart + op.text.length)
        if (!PromoFilter.hasOperationSignal(full, lower, merchantRaw != null, compact = false, external = externalSignal)) return null
        val service = merchantRaw?.let { ServiceCatalog.matchText(it)?.takeIf { s -> s.key !in AMBIGUOUS_SERVICES } }
        var merchant = merchantRaw?.let { cleanTxMerchant(it) }
        val cyrillic = lower.any { it in 'а'..'я' }
        if (op.text.contains("перевод") && cyrillic) {
            merchant = when {
                merchant != null && op.type == TxType.INCOME -> "Перевод от $merchant"
                merchant != null -> "Перевод $merchant"
                op.type == TxType.INCOME -> "Входящий перевод"
                else -> "Перевод"
            }
        } else if (merchant == null && op.type == TxType.INCOME) {
            merchant = incomeLabel(lower, cyrillic)
        }
        val purchase = op.type == TxType.EXPENSE && PURCHASE_OP.containsMatchIn(op.text)
        return Amountless(op.type, purchase, merchant, service)
    }

    /**
     * Merchant carried by a field on its own (no operation / amount in it): a short plain name such as the notification
     * title "Пятёрочка". Returns null for bank names, phone numbers, sentences and balance / operation texts.
     */
    fun merchantFromField(field: String): String? {
        val s = normalize(field)
        if (s.isEmpty() || s.length > 40 || NEWLINE in s) return null
        val lower = fold(s)
        if (hasAny(lower, TX_BALANCE_WORDS) || EXPENSE_OP.containsMatchIn(lower) || INCOME_OP.containsMatchIn(lower)) return null
        if (OTP.containsMatchIn(lower) || TX_AD.containsMatchIn(lower) || s.any { it.isDigit() }) return null
        if (s.split(' ').size > 4 || s.endsWith(".") && s.count { it == '.' } > 1) return null
        return cleanTxMerchant(s)
    }

    /** "по карте *1234", "with card ..." and similar are descriptions of the payment instrument, not merchants. */
    private val NOT_MERCHANT_START = Regex("""^(?iu)(?:по|за|with|using|via|card|карт\p{L}*|сч[её]т\p{L}*)(?![\p{L}])""")

    /** Merchant mentioned after [from] (the end of the operation word) when there is no amount to anchor on. */
    private fun extractMerchantAfter(full: String, from: Int): String? {
        for (seg in SEGMENT_SPLIT.split(full.substring(from)).take(3)) {
            if (NOT_MERCHANT_START.containsMatchIn(seg.trim())) continue
            segmentToMerchant(seg)?.let { return it }
        }
        return null
    }

    private val PURCHASE_OP = Regex(
        """(?<![\p{L}])(?:покупка|покупку|оплата(?![\p{L}])|оплачен\S*|списание|списано|платеж(?![\p{L}])|purchase|spent|charged|you paid|paid to|card payment|payment of|payment to|сатып алу|төленді)""",
    )

    /** A balance value announced by "Баланс / Доступно / Остаток / Available / Balance". */
    data class ParsedBalance(val value: Double, val currency: String)

    private val BALANCE_LABEL = Regex(
        """(?<![\p{L}])(?:баланс\S*|доступно|остаток|остатк\S*|қалдық\S*|қолжетімді|залиш\S*|калдык\S*|qoldiq|balans\S*|qalıq|bakiye|kullanılabilir|մնացորդ|ნაშთი|balance|available|avail\.?|ост\.)""",
        RegexOption.IGNORE_CASE,
    )

    /** First balance value in [text], or null. Amounts after other words are not balances. */
    fun parseBalance(text: String): ParsedBalance? {
        val full = normalize(text)
        val lower = fold(full)
        for (label in BALANCE_LABEL.findAll(lower)) {
            val end = label.range.last + 1
            var window = full.substring(end, minOf(full.length, end + 45))
            val nl = window.indexOf(NEWLINE)
            if (nl >= 0) window = window.substring(0, nl)
            val c = firstMoney(window, lower) ?: continue
            return ParsedBalance(c.amount, c.currency)
        }
        return null
    }

    private fun firstMoney(window: String, lower: String): Candidate? {
        val found = ArrayList<Candidate>()
        for (m in PREFIX_FORM.findAll(window)) {
            val cur = currencyCode(m.groupValues[1], lower) ?: continue
            val amount = parseMoney(m.groupValues[2]) ?: continue
            found += Candidate(m.range.first, m.range.last + 1, amount, cur)
        }
        for (m in SUFFIX_FORM.findAll(window)) {
            val cur = currencyCode(m.groupValues[2], lower) ?: continue
            val amount = parseMoney(m.groupValues[1]) ?: continue
            found += Candidate(m.range.first, m.range.last + 1, amount, cur)
        }
        return found.minByOrNull { it.start }
    }

    /** A 4-digit group followed by a currency is an amount, not a card mask. */
    private const val NOT_MONEY = """(?!\d)(?!\s?(?:[₽$€£]|р(?![\p{L}])|руб|rub|usd|eur))"""

    private val MASK_STAR = Regex("""[*•·]\s?(\d{4})(?!\d)""")
    private val MASK_WORD = Regex(
        """(?iu)(?<![\p{L}])(?:карт\p{L}*|card|сч[её]т\p{L}*|account)\s*[:№#]?\s*[*•·.]*\s?(\d{4})$NOT_MONEY""",
    )
    private val MASK_SCHEME = Regex("""(?iu)(?<![\p{L}])(?:mir|visa|mc|mastercard|maestro|мир)[\s\-*•·]*(\d{4})$NOT_MONEY""")

    /** Last 4 digits of a card / account mentioned as "*1234", "карта ••1234", "MIR-1234", "Visa1234"; null if none. */
    fun extractCardMask(text: String): String? {
        val s = normalize(text)
        return MASK_STAR.find(s)?.groupValues?.get(1)
            ?: MASK_WORD.find(s)?.groupValues?.get(1)
            ?: MASK_SCHEME.find(s)?.groupValues?.get(1)
    }

    /** Cheap pre-filter: the text contains an expense / income operation word. */
    fun looksLikeTransaction(text: String): Boolean {
        val lower = fold(normalize(text))
        return INCOME_OP.containsMatchIn(lower) || EXPENSE_OP.containsMatchIn(lower) || PHONE_TOPUP.containsMatchIn(lower)
    }

    private class Operation(val type: TxType, val text: String)

    private fun findOperation(lower: String): Operation? {
        PHONE_TOPUP.find(lower)?.let { return Operation(TxType.EXPENSE, it.value) }
        val income = listOfNotNull(INCOME_OP.find(lower), INCOME_TRANSFER_FORM.find(lower)).minByOrNull { it.range.first }
        val expense = EXPENSE_OP.find(lower)
        return when {
            income == null && expense == null -> null
            expense == null -> Operation(TxType.INCOME, income!!.value)
            income == null -> Operation(TxType.EXPENSE, expense.value)
            income.range.first <= expense.range.first -> Operation(TxType.INCOME, income.value)
            else -> Operation(TxType.EXPENSE, expense.value)
        }
    }

    private fun incomeLabel(opText: String, cyrillic: Boolean): String = when {
        cyrillic -> when {
            "зарплат" in opText -> "Зарплата"
            "аванс" in opText -> "Аванс"
            "кэш" in opText || "кеш" in opText -> "Кэшбэк"
            "возврат" in opText || "отмена" in opText || "вернул" in opText -> "Возврат"
            "пополнен" in opText -> "Пополнение"
            else -> "Поступление"
        }
        else -> when {
            "salary" in opText || "payroll" in opText -> "Salary"
            "cash" in opText -> "Cashback"
            "refund" in opText || "money back" in opText -> "Refund"
            "deposit" in opText -> "Deposit"
            else -> "Income"
        }
    }

    // ---- tables (folded text)

    private val EXPENSE_OP = Regex(
        """(?<![\p{L}])(?:покупка|покупку|оплата(?![\p{L}])|оплачен\S*|оплатил\S*|списание|списано|списан(?![\p{L}])|платеж(?![\p{L}])|снятие|снято|выдача наличных|расход(?![\p{L}])|перевод(?![\p{L}])|переведен\S*|отправил\S*|комисси\S*|purchase|spent|debited|withdrawal|withdrew|charged|sent|you paid|paid(?![\p{L}])|paid to|card payment|payment of|payment to|сатып алу|төлем(?![\p{L}])|аударым(?![\p{L}])|төленді""" +
            """|payment(?=\s+(?:[$€£]|\d|(?:usd|eur|gbp|kzt|rub)(?![\p{L}])))|списали|потрачено|трата(?![\p{L}])|сняли|withdrawn|transaction of|transferred""" +
            """|списання|переказ(?![\p{L}])|зняття|видача готівки|сплачено|аплата|спісанне|пакупка""" +
            """|to['ʻ’]lov|xarid|yechildi|chiqim|o['ʻ’]tkazma|тўлов|харид|ечилди""" +
            """|төлөм|которуу|чыгарылды|шегерілді""" +
            """|ödəniş|ödənildi|məxaric|alış(?![\p{L}])|köçürmə|nağdlaşdırma""" +
            """|harcama|ödeme|alışveriş|para çekme|çekilen|gönderilen""" +
            """|գնում|վճարում|փոխանցում|կանխիկացում|გადახდა|შესყიდვა|გადარიცხვა|განაღდება)""",
    )

    private val INCOME_OP = Regex(
        """(?<![\p{L}])(?:зачислен\S*|пополнен\S*|поступлен\S*|поступил\S*|входящ\S*\s+перевод|вам\s+перевел\S*|вам\s+отправил\S*|получен\S*\s+перевод|получил\S*\s+перевод|перевод\s+получен|перевод\s+от|зарплат\S*|аванс(?![\p{L}])|кэшбэк\S*|кешбэк\S*|кэшбек\S*|кешбек\S*|cashback|cash back|возврат\S*|вернул\S*|отмена\s+(?:покупки|оплаты|операции)|refund\S*|received|credited|deposit\S*|incoming|money back|salary|payroll|толықтыру\S*|толықтырылды|түсім(?![\p{L}])|түсті(?![\p{L}])""" +
            """|зарахуван\S*|поповнен\S*|надходжен\S*|повернен\S*|залічэнн\S*|залічан\S*""" +
            """|kirim|tushum|to['ʻ’]ldiril\S*|кирим|тушум|киреше|толукталды|толуктоо""" +
            """|mədaxil|daxil olan|daxil oldu|gelen|yatırıldı|yatan|para geldi|iade(?![\p{L}])""" +
            """|մուտք|համալրում|ჩარიცხვა|ჩაირიცხა)""",
    )

    /** Sber style "Перевод 5000р от Иван И." – the sender follows the amount; outgoing "на ..." is excluded. */
    private val INCOME_TRANSFER_FORM = Regex("""(?<![\p{L}])перевод(?:(?!\sна\s)[^.\n]){0,40}?\sот\s+\p{L}""")

    private val PHONE_TOPUP = Regex(
        """(?<![\p{L}])(?:пополнени|поповненн)\S*\s+(?:мобильн\S*|мобільн\S*|телефон\S*|баланса\s+(?:телефона|номера)|счета\s+телефона)""",
    )

    /** Declined / failed / upcoming / internal operations that must never become a transaction. */
    private val TX_IGNORE_WORDS = listOf(
        "отклонен", "declined", "недостаточно средств", "insufficient", "payment failed", "не удалось", "failed",
        "отказ", "не выполнен", "не прошла", "не прошел", "заблокирован", "blocked", "rejected",
        "будет списан", "спишется", "спишем", "запланирован", "предстоящ", "напоминаем", "will be charged", "upcoming",
        "скоро спис", "завтра спис", "ожидает",
        "между своими", "между счетами", "между вашими", "накопительн", "копилк", "own accounts", "between your accounts",
        "перевод себе",
        "відхилен", "відмов", "недостатньо", "буде списано", "між своїми", "між власними", "адхілен",
        "rad etildi", "imtina", "uğursuz", "reddedil", "yetersiz", "başarısız", "kendi hesap", "уурсуз", "უარყოფ", "մերժվ",
    )

    private val TX_AD = Regex(
        """(?<![\p{L}])(?:акци[яиюе]|промокод\S*|скидк\S*|предложени\S*|одобрен\S*|оформи(?![\p{L}])\S*|оформите|получите|только до|жмите|подробнее|реклам\S*|кредитн\S* лимит|рассрочк\S*|выгодн\S*|специальн\S*|приглаша\S*|успей\S*|дарим|розыгрыш|sale|promo|offer|discount|apply now|limited time|рекомендуем|до\s+\d[\d\s]*%|кредит\S*|ставк\S*|депозит\S*|рассрочк\S*|сыйақы\S*|несие\S*|акція(?![\p{L}])|знижк\S*|kampanya\S*|chegirma\S*|aksiya\S*|endirim\S*)""",
    )

    private val TX_BALANCE_HINTS = listOf("баланс", "доступно", "остаток", "balance", "available", "қалдық", "қолжетімді")

    private val TX_BALANCE_WORDS = listOf(
        "баланс", "доступно", "остаток", "остатк", "balance", "available", "avail.", "ост.", "лимит", "limit",
        "қалдық", "қолжетімді",
        "залиш", "калдык", "qoldiq", "balans", "qalıq", "bakiye", "kullanılabilir", "даступна", "астатак", "մնացորդ", "ნაშთი",
    )

    private val CARD_MASK = Regex("""\*\s?\d{3,4}|(?iu:карт\S*|card|счет|счёт|mir|visa|mc)\s?\d{4}""")

    // ---- merchant

    private val SEGMENT_SPLIT = Regex("""(?<!\s\p{Lu})[.,;!?|]\s+|\s*\n+\s*|\s+[|]\s+|\s[-–—]\s""")

    private val BALANCE_CUT = Regex(
        """(?iu)(?<![\p{L}])(?:баланс|доступно|остаток|остат\S*|қалдық\S*|қолжетімді|залиш\S*|калдык\S*|qoldiq|balans\S*|qalıq|bakiye|kullanılabilir|մնացորդ|ნაშთი|balance|available|avail\S*|ост(?![\p{L}])|кэшбэк|кешбэк|cashback|комисси\S*|лимит|limit|сч[её]т|account)""",
    )

    private val LEADING_NOISE = Regex(
        """^\s*(?:(?iu:mir|visa|mc|мир|maestro|mastercard|сч[её]т|счет|карта|карты|card)[\s\-*:]*\*?\d{2,4}|\*\d{2,4}|\d{1,2}:\d{2}(?::\d{2})?|\d{2}\.\d{2}(?:\.\d{2,4})?|(?iu:покупка|покупку|оплата|списание|платеж|платёж|перевод|purchase|payment|успешно|выполнена|выполнен|одобрена|sms|смс|списання|переказ|аплата|harcama|ödeme|alışveriş|yapıldı|xarid|to['ʻ’]lov|ödəniş|alış|сатып алу|төлөм|kart|karta|картка|картою|сума|гадахда|გადახდა|գնում|վճարում)(?![\p{L}])|(?iu:зачислен|пополнен|поступлен|поступил|входящ|зарплат|аванс|кэшбэк|кешбэк|кэшбек|возврат|снят|списан|оплачен|оплатил|получен|получил|переведен|комисси|расход|операци|spent|received|credited|charged|sent|paid|debited|purchase|withdrawal|deposit|refund|cashback|salary|payroll)\S*|(?iu:at|in|to|from|by|on|via|в|во|на|от|через|вы|вам|you|your)(?![\p{L}])|(?iu:за\s+(?:покупк\S*|оплат\S*|заказ\S*|подписк\S*|услуг\S*))(?![\p{L}])|[.,:;*\-–—…\s]+)""",
    )

    private val BEFORE_PREPOSITION = Regex("""(?iu)(?<![\p{L}])(?:в|at|to|from|от|by)\s+\S""")

    private val TRAILING_AMOUNT_WORDS = Regex("""(?iu)\s+(?:на\s+сумму|в\s+сумме|сумма|на)\s*$""")

    private val BANK_OR_NOISE_NAMES = setOf(
        "сбербанк", "сбер", "sber", "sberbank", "alfabank", "alfa-bank", "raiffeisen", "gazprombank", "sovcombank", "pochtabank", "сбербанк онлайн", "т-банк", "т банк", "тинькофф", "tinkoff", "t-bank", "альфа-банк", "альфа банк",
        "втб", "vtb", "halyk", "halyk bank", "халык", "jusan", "forte", "forte bank", "freedom", "freedom bank", "каспи", "kaspi pay", "kaspi.kz", "home credit", "bcc", "евразийский", "eurasian", "сбербанк онлайн", "озон банк", "ozon банк", "яндекс пэй", "яндекс банк", "kaspi", "kaspi gold", "alatau city bank", "alatau city", "алатау сити банк", "алатау сити", "alatau", "jusan bank", "mbank", "click", "payme", "birbank", "garanti", "monobank", "privat24", "карта", "счет", "счёт",
        "баланс", "visa", "mir", "мир", "mastercard", "sms", "смс", "rub", "rur", "usd", "eur", "kzt", "успешно", "операция",
        "транзакция", "уведомление", "банк", "bank", "card", "account", "pay", "оплата", "покупка", "списание", "перевод",
    )

    private val CITY_COUNTRY_TAIL = setOf(
        "RU", "RUS", "RUSSIA", "KZ", "KAZ", "BY", "BLR", "US", "USA", "GB", "GBR", "MOSKVA", "MOSCOW", "SPB",
        "SANKT-PETERBURG", "SAINT-PETERSBURG", "SANKT", "PETERBURG", "ALMATY", "ASTANA", "MINSK", "KAZAN", "EKATERINBURG",
        "NOVOSIBIRSK", "KRASNODAR", "SOCHI", "DUBAI", "ARE", "TUR", "ISTANBUL", "MOSCOW,", "G", "OBL",
    )

    private val BANK_SUFFIX = Regex("""(?iu)(?:банк|bank|банка)$""")
    private val DIGITS_ONLY = Regex("""^[\p{N}.,:*#№\-/]+$""")
    private val HASH_NUM = Regex("""^[#№]\S*\d\S*$""")
    private val MERCHANT_WORD_SPLIT = Regex("""[\s*]+""")

    /** Raw (uncleaned) merchant text near the amount, or null. */
    private fun extractTxMerchant(full: String, money: Candidate, type: TxType): String? {
        val after = full.substring(money.end)
        for (seg in SEGMENT_SPLIT.split(after).take(4)) {
            segmentToMerchant(seg)?.let { return it }
        }
        val before = full.substring(0, money.start)
        // Merchant before the amount ("Оплата в OZON на сумму 799 RUR") is trusted only behind a preposition.
        val last = SEGMENT_SPLIT.split(before).lastOrNull().orEmpty()
        if (BEFORE_PREPOSITION.containsMatchIn(last)) segmentToMerchant(last, trailingAmountWords = true)?.let { return it }
        return null
    }

    private fun segmentToMerchant(segment: String, trailingAmountWords: Boolean = false): String? {
        var s = segment
        val cut = BALANCE_CUT.find(s)
        if (cut != null) s = s.substring(0, cut.range.first)
        if (trailingAmountWords) s = s.replace(TRAILING_AMOUNT_WORDS, "")
        while (true) {
            val m = LEADING_NOISE.find(s) ?: break
            if (m.value.isEmpty()) break
            s = s.substring(m.value.length)
        }
        if (trailingAmountWords) s = s.replace(TRAILING_AMOUNT_WORDS, "")
        s = s.trim()
        if (s.isEmpty()) return null
        return s.takeIf { cleanTxMerchant(it) != null }
    }

    /** Human readable merchant: known brand display name, otherwise de-noised and title-cased. */
    private fun cleanTxMerchant(raw: String): String? {
        var s = raw.trim(' ', ',', ';', ':', '!', '?', '(', ')', '[', ']', '"', '\'', '«', '»', '*', '-', '/')
        val keepDot = Regex("""(?:^|\s)\p{Lu}\.$""").containsMatchIn(s)
        s = s.trim('.', ' ')
        if (s.isEmpty()) return null

        val tokens = MERCHANT_WORD_SPLIT.split(s).filter { it.isNotBlank() }.toMutableList()
        tokens.removeAll { DIGITS_ONLY.matches(it) || HASH_NUM.matches(it) }
        while (tokens.size > 1 && (tokens.last().uppercase() in CITY_COUNTRY_TAIL || CODE_LIKE.matches(tokens.last()))) {
            tokens.removeAt(tokens.lastIndex)
        }
        if (tokens.isEmpty()) return null
        val joined = tokens.joinToString(" ")
        if (joined.none { it.isLetter() } || joined.length < 2) return null
        if (joined.lowercase().replace('ё', 'е') in BANK_OR_NOISE_NAMES) return null
        if (tokens.size <= 3 && BANK_SUFFIX.containsMatchIn(tokens.last())) return null

        MerchantNames.lookup(joined)?.let { return it }

        var out = joined.removePrefix("www.").removePrefix("WWW.")
        if (out.length > 40) out = out.take(40).trim()
        val letters = out.filter { it.isLetter() }
        out = if (letters.length > 1 && letters.none { it.isLowerCase() }) {
            out.split(' ').filter { it.isNotEmpty() }.joinToString(" ") { w -> w.lowercase().replaceFirstChar { c -> c.uppercase() } }
        } else {
            out.replaceFirstChar { c -> if (c.isLowerCase()) c.uppercase() else c.toString() }
        }
        if (keepDot && !out.endsWith(".")) out += "."
        return out
    }
}

/** Result of [ChargeParser.parseTransaction]. [merchant] is cleaned for display; [service] is a matched catalog service. */
data class ParsedTransaction(
    val type: TxType,
    val amount: Double,
    val currency: String,
    val merchant: String?,
    val service: KnownService?,
)

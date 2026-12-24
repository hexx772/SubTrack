package app.subtrack.detection

import app.subtrack.domain.model.AmountRule
import app.subtrack.domain.model.RuleKind
import java.security.MessageDigest

/**
 * v4: rejects advertising / informational / security / upcoming-charge texts before they can become transactions.
 * Pure Kotlin, no Android types. All text arguments are "folded" by [fold] (lowercase, ё -> е) inside.
 *
 * Two tiers: a *hard* promo marker rejects the text always; a *soft* one (see [ChargeParser]) is overridden by a
 * strong "real operation" context (a card mask or a balance). Operation-shaped text additionally needs one of the
 * operation signals described at [hasOperationSignal].
 */
object PromoFilter {

    /** Lowercase, ё -> е; keeps the length (Turkish "İ" would otherwise become two chars). */
    fun fold(s: String): String = s.replace('İ', 'I').lowercase().replace('ё', 'е')

    fun isSecurity(full: String): Boolean = SECURITY.containsMatchIn(fold(full))

    fun isNotDone(full: String): Boolean = NOT_DONE.containsMatchIn(fold(full))

    // ---------------------------------------------------------------- hard promo markers

    private const val L = """(?<![\p{L}])"""

    private val HARD_PROMO = Regex(
        L + "(?:" + listOf(
            """акци[яиюей](?![\p{L}])""", """промокод\S*""", """промо(?![\p{L}])""", """выиграй\S*""", """выигра\S*""",
            """розыгрыш\S*""", """в подарок""", """подарок""", """подарк\S*""", """подарим""", """дарим""",
            """получите""", """получи(?![\p{L}])""", """оформите""", """оформи(?![\p{L}])""", """подключите""",
            """подключи(?![\p{L}])""", """предлага\S*""", """предодобрен\S*""", """вам\s+одобрен\S*""",
            """приглаша\S*""", """успейте""", """успей(?![\p{L}])""", """переходите""", """перейдите""",
            """узнайте""", """узнай(?![\p{L}])""", """подписывайтесь""", """подпишитесь""", """не пропустите""",
            """только до""", """до конца акции""", """распродаж\S*""", """обновите""", """обновление приложения""",
            """новый курс""", """курс валют""", """курс\s+(?:доллар|евро|рубл|тенге|usd|eur)\S*""", """жмите""",
            """реклам\S*""", """бонус\S*""", """% годовых""", """годовых""", """ваша выгода""",
            """(?:скидк\S*|кэшбэк\S*|кешбэк\S*|cashback|бонус\S*|выгод\S*)\s+(?:до|от|up to)""",
            """(?:до|от|up to)\s+\d[\d\s.,]*\s?%""",
            """посмотрите""", """попробуйте""", """без комисси\S*""", """в нашем приложении""", """станьте""", """присоединяйтесь""", """участвуйте""",
            """сыграйте""", """скачайте""", """акционн\S*""", """специальное предложение""", """лучшее предложение""",
            """sale(?![\p{L}])""", """promo(?![\p{L}])""", """promotion\S*""", """discount\S*""", """apply now""",
            """limited time""", """win(?![\p{L}])""", """get up to""", """up to \d""", """download the app""",
            """update the app""", """subscribe to""", """join now""", """exclusive offer""", """special offer""",
            // ua / uz / az / tr marketing
            """акція(?![\p{L}])""", """знижк\S*""", """подарунок\S*""", """aksiya\S*""", """chegirma\S*""",
            """endirim\S*""", """hədiyyə\S*""", """kampanya\S*""", """indirim\S*""", """hediye\S*""", """fırsat\S*""",
            // kz marketing
            """жеңілдік\S*""", """науқан\S*""", """сыйлық\S*""", """ұтыс\S*""", """қолданбаны жаңарт\S*""",
        ).joinToString("|") + ")",
    )

    /** Upcoming / conditional / failed / declined: the money has NOT moved (yet). */
    private val NOT_DONE = Regex(
        L + "(?:" + listOf(
            """будет\s+(?:списан|выполнен|произведен|совершен|снят|удержан)\S*""", """будут\s+списан\S*""",
            """списан\S*\s+(?:завтра|через|в\s+течение)""", """спишется""", """спишем""", """спишут""",
            """спиш\S*\s+(?:завтра|через)""", """снимется""", """напоминаем""", """напоминание""", """предстоящ\S*""",
            """запланирован\S*""", """скоро спис\S*""", """завтра спис\S*""", """ожидает""", """will be (?:charged|debited)""",
            """upcoming""", """reminder""", """due (?:on|in|tomorrow)""", """next payment""", """следующий платеж""",
            """не хватает""", """превышен\S*\s+лимит""", """лимит\s+превышен""", """ошибка""",
            """отклонен\S*""", """declined""", """недостаточно средств""", """insufficient""", """payment failed""",
            """не удалось""", """failed""", """отказ\S*""", """не выполнен\S*""", """не прошла""", """не прошел""",
            """заблокирован\S*""", """blocked""", """rejected""", """отменен\S*\s+(?:платеж|оплата)\S*""",
            """жеткіліксіз""", """қабылданбады""", """қате""",
            // ua / by / uz / az / ge / am / tr
            """відхилен\S*""", """відмов\S*""", """недостатньо""", """буде списано""", """адхілен\S*""",
            """rad etildi""", """mablag' yetarli emas""", """imtina""", """uğursuz""", """уурсуз""", """უარყოფ\S*""",
            """մերժվ\S*""", """reddedil\S*""", """yetersiz""", """başarısız""", """gerçekleştirilemedi""",
        ).joinToString("|") + ")",
    )

    /** Login / security / one-time-code messages. */
    private val SECURITY = Regex(
        L + "(?:" + listOf(
            """вход(?![\p{L}])""", """входа(?![\p{L}])""", """новый вход""", """авторизаци\S*""", """новое устройство""",
            """новом устройстве""", """подозрительн\S*""", """безопасност\S*""", """мошенни\S*""", """sign[- ]?in""",
            """log[- ]?in""", """logged in""", """new device""", """suspicious""", """security alert""", """подтвердите""",
            """смена пароля""", """пароль""", """password""", """otp(?![\p{L}])""", """одноразов\S*""", """никому не \S+""",
            """код\s*[:\-]?\s*\d{4,8}""", """code\s*[:\-]?\s*\d{4,8}""", """код подтвержден\S*""",
            """verification code""", """security code""", """confirmation code""", """one-time""",
            """şifre\S*""", """parol(?![\p{L}])""", """tasdiqlash kodi""", """təsdiq kodu""", """doğrulama kodu""",
            """kodi?\s*[:\-]?\s*\d{4,8}""", """კოდი""", """կոդ""",
        ).joinToString("|") + ")",
    )

    private val URL_STRONG = Regex(
        """https?://|(?<![\p{L}\p{N}])[\p{L}\p{N}\-]+\.(?:kz|ru|com|by|uz|ua|net|org|app|link|me|ly|io)/\S|(?<![\p{L}\p{N}])t\.me/|bit\.ly""",
    )

    /** "www." is also legitimate inside a merchant descriptor, so it only counts without a strong context. */
    private val URL_WEAK = Regex("""(?<![\p{L}\p{N}])www\.""")

    /** Amount immediately introduced by a bound word: "до 2 000 000 ₸", "от 5 000 ₸", "up to $100". */
    private val BOUND_BEFORE_AMOUNT = Regex(
        """(?:^|[\s(:;,.])(?:до|от|up to|from|more than|менее|более|свыше|минимум|мин\.?|макс\.?|максимум|дейін)\s*$""",
    )

    // ---------------------------------------------------------------- operation signals

    private val CARD_OR_ACCOUNT = Regex(
        """[*•·]\s?\d{3,4}(?!\d)|(?iu:(?<![\p{L}])(?:карт\p{L}*|картк\p{L}*|kart\p{L}*|karta|card|сч[её]т\p{L}*|account|mir|visa|mc|mastercard|maestro|мир|gold|kaspi gold|kaspi red)[\s\-*•·:]*\d{4})""",
    )

    private val CARD_WORD = Regex("""(?iu)(?<![\p{L}])(?:по\s+)?(?:карт\p{L}*|сч[её]т\p{L}*|card|account)(?![\p{L}])""")

    private val BALANCE_HINT = Regex(
        """(?<![\p{L}])(?:баланс\S*|доступно|остаток|остатк\S*|ост\.|balance|available|avail\.?|қалдық\S*|қолжетімді|залиш\S*|калдык\S*|qoldiq|balans\S*|qalıq|bakiye|kullanılabilir|մնացորդ|ნაშთი)""",
    )

    private val TIME_STAMP = Regex("""(?<![\d:])\d{1,2}:\d{2}(?![\d])|\d{2}\.\d{2}\.\d{2,4}""")

    fun hasCardMask(full: String): Boolean = CARD_OR_ACCOUNT.containsMatchIn(full) || ChargeParser.extractCardMask(full) != null

    fun hasBalanceHint(lower: String): Boolean = BALANCE_HINT.containsMatchIn(lower)

    fun hasTimestamp(full: String): Boolean = TIME_STAMP.containsMatchIn(full)

    /** A card mask or a balance: the context in which soft ad words ("кредит", "скидка") are tolerated. */
    fun hasStrongContext(full: String, lower: String): Boolean = hasCardMask(full) || hasBalanceHint(lower)

    /**
     * True when [full] is advertising / an informational or security text / an upcoming or failed operation,
     * independent of any amount. Soft ad words are handled by the parser (they depend on the context).
     */
    fun isHardPromo(full: String): Boolean {
        val lower = fold(full)
        if (NOT_DONE.containsMatchIn(lower) || SECURITY.containsMatchIn(lower)) return true
        return isAdvertising(full)
    }

    /** Only the advertising part of [isHardPromo] (used for subscription detection, where upcoming charges are welcome). */
    fun isAdvertising(full: String): Boolean {
        val lower = fold(full).replace("apple.com/bill", "").replace("itunes.com/bill", "")
        if (HARD_PROMO.containsMatchIn(lower)) return true
        if (URL_STRONG.containsMatchIn(lower)) return true
        val strong = hasStrongContext(full, lower)
        if (!strong && URL_WEAK.containsMatchIn(lower)) return true
        if (full.count { it == '!' } >= 2) return true
        if (full.contains('?') && !strong) return true
        return false
    }

    /** True when the amount that starts at [amountStart] is preceded by "до" / "от" / "up to" (an offer bound, not a sum). */
    fun amountIsBound(full: String, amountStart: Int): Boolean {
        val from = maxOf(0, amountStart - 14)
        return BOUND_BEFORE_AMOUNT.containsMatchIn(fold(full.substring(from, amountStart)))
    }

    /**
     * An operation-shaped message must show at least one sign of a real operation: a card / account mask, a balance,
     * a merchant (or a transfer party), a time stamp; a very short one-line notice whose amount directly follows the
     * operation word ("Пополнение 50 000 ₸", "Покупка 350 ₽") is accepted as is when [compact].
     */
    fun hasOperationSignal(
        full: String,
        lower: String,
        hasMerchant: Boolean,
        compact: Boolean,
        external: Boolean = false,
    ): Boolean =
        external || hasMerchant || hasCardMask(full) || hasBalanceHint(lower) || hasTimestamp(full) ||
            CARD_WORD.containsMatchIn(full) ||
            (compact && full.length <= COMPACT_MAX && full.trim().count { it == '\n' } <= 1)

    private const val COMPACT_MAX = 70
}

/** v4: notification metadata (channel id / category) that marks a notification as marketing. */
object NotificationMeta {
    private val PROMO_CHANNEL = Regex(
        """promo|marketing|advert|news|offer|акци|реклам|новост|рассылк|newsletter|campaign|discount|скидк|маркетинг""",
        RegexOption.IGNORE_CASE,
    )

    private val PROMO_CATEGORIES = setOf("promo", "recmnd", "social")

    fun isPromoChannel(channelId: String?): Boolean = !channelId.isNullOrBlank() && PROMO_CHANNEL.containsMatchIn(channelId)

    /** [category] is the `Notification.category` string ("promo", "recmnd", "social", ...). */
    fun isPromoCategory(category: String?): Boolean = category != null && category in PROMO_CATEGORIES

    fun isPromotional(channelId: String?, category: String?): Boolean = isPromoChannel(channelId) || isPromoCategory(category)
}

/**
 * v4: the "shape" of a notification: lowercase text with digits / amounts / masks / dates / times replaced by
 * placeholders. Only the hash of the shape is ever stored; the text itself never is.
 */
object NotificationShape {
    private val MASK = Regex("""[*•·]\s?\d{2,4}""")
    private val NUMBER = Regex("""\d+(?:[ .,:/]\d+)*""")
    private val SPACES = Regex("""\s+""")

    fun shape(text: String): String {
        val folded = TransactionHash.normalizeText(text)
        return folded.replace(MASK, "*#").replace(NUMBER, "#").replace(SPACES, " ").trim()
    }

    /** Short hex digest of [shape]; empty text gives null. */
    fun hash(text: String): String? {
        val s = shape(text)
        if (s.isEmpty()) return null
        return MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }.take(32)
    }
}

/** v4: matching of user rules against detections. */
object AmountRuleMatcher {

    /** AMOUNT rule for [merchantKey]: same package first, then the same merchant from any package (newest first). */
    fun findAmount(rules: List<AmountRule>, sourcePackage: String, merchantKey: String): AmountRule? {
        if (merchantKey.isEmpty()) return null
        val candidates = rules.filter {
            it.kind == RuleKind.AMOUNT && it.merchantKey == merchantKey && (it.amount ?: 0.0) > 0.0
        }
        return candidates.firstOrNull { it.sourcePackage == sourcePackage }
            ?: candidates.maxWithOrNull(compareBy<AmountRule> { it.createdAt }.thenBy { it.id })
    }

    /** True when an IGNORE rule covers this package + channel + shape. A rule without a channel matches every channel. */
    fun isIgnored(rules: List<AmountRule>, sourcePackage: String, channelId: String?, shapeHash: String?): Boolean {
        if (shapeHash == null) return false
        return rules.any {
            it.kind == RuleKind.IGNORE && it.sourcePackage == sourcePackage && it.shapeHash == shapeHash &&
                (it.channelId == null || it.channelId == channelId)
        }
    }
}

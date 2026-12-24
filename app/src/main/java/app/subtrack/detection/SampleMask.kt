package app.subtrack.detection

/**
 * Hides what a message is about before the user shares it as an example: every digit becomes "#" (amounts, card and
 * account numbers, phones, dates) and every word that may be a name (a person, a shop) becomes letters "Aaa".
 * Common banking words and ordinary lowercase words stay, so the wording can still be taught to the parser.
 */
object SampleMask {
    private val KEEP = setOf(
        // ru / by / ua
        "покупка", "оплата", "списание", "списано", "списали", "оплачено", "платеж", "платёж", "перевод", "зачисление",
        "поступление", "пополнение", "снятие", "возврат", "трата", "расход", "доход", "операция", "карта", "карты",
        "картка", "счет", "счёт", "баланс", "доступно", "остаток", "залишок", "сумма", "комиссия", "кэшбэк",
        "успешно", "отклонено", "отклонена", "недостаточно", "средств", "руб", "тг", "тенге", "сум", "сом", "грн",
        "аплата", "спісанне", "переказ", "поповнення", "зарахування", "списання",
        // kk / ky / uz
        "сатып", "алу", "алуу", "төлем", "төлөм", "аударым", "которуу", "қалдық", "xarid", "to'lov", "o'tkazma",
        "kirim", "chiqim", "karta", "balans", "qoldiq", "so'm",
        // az / tr
        "ödəniş", "alış", "mədaxil", "məxaric", "harcama", "ödeme", "alışveriş", "bakiye", "kart", "tutar", "işlem",
        // en
        "purchase", "payment", "paid", "spent", "charged", "debit", "credit", "transfer", "withdrawal", "deposit",
        "refund", "card", "account", "balance", "available", "amount", "transaction", "declined",
        // currency codes and card schemes
        "rub", "usd", "eur", "kzt", "kgs", "uzs", "uah", "byn", "azn", "amd", "gel", "try", "tl", "br",
        "visa", "mastercard", "mir", "мир", "mc",
        // ar / ka
        "գնում", "վճարում", "մնացորդ", "გადახდა", "შესყიდვა", "ნაშთი",
    )

    /** Words that are followed by a person or a shop, even a lowercase one. */
    private val NAME_AFTER = setOf("от", "для", "кому", "получатель", "отправитель", "from", "to", "at", "в", "у")

    private val TOKEN = Regex("""[\p{L}\p{M}]+(?:['ʻ’\-][\p{L}\p{M}]+)*""")
    private val DIGIT = Regex("""\p{Nd}""")

    fun mask(text: String): String {
        var previous = ""
        val words = TOKEN.replace(text) { m ->
            val word = m.value
            val folded = word.lowercase().replace('ё', 'е').replace('ʻ', '\'').replace('’', '\'')
            val afterName = previous in NAME_AFTER
            previous = folded
            val plainLower = word.none { it.isUpperCase() || it.isTitleCase() }
            when {
                folded in KEEP || word.lowercase() in KEEP -> word
                plainLower && !afterName -> word
                else -> hide(word)
            }
        }
        return DIGIT.replace(words, "#")
    }

    private fun hide(word: String): String = buildString {
        for (c in word) {
            val latin = c in 'a'..'z' || c in 'A'..'Z'
            append(
                when {
                    !c.isLetter() -> c
                    c.isUpperCase() -> if (latin) 'A' else 'А'
                    else -> if (latin) 'a' else 'а'
                },
            )
        }
    }
}

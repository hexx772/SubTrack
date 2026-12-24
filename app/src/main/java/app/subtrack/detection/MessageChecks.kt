package app.subtrack.detection

/** Why a money-looking message of an allowed source was not recorded. */
enum class MissReason { NO_OPERATION, NO_AMOUNT, AD, NOT_COMPLETED }

/** Pure checks on whole notification texts (unit tested). */
object MessageChecks {

    /**
     * The bar for an app nobody vouched for: a completed operation with an amount and a currency, AND a card mask or
     * a balance; no ads, codes, chats, taxi or delivery texts.
     */
    fun looksLikeBankOperation(fields: NotificationFields): Boolean {
        if (fields.messages.isNotEmpty()) return false // a conversation
        val candidates = fields.candidates()
        val all = candidates.joinToString("\n")
        if (all.isBlank() || PromoFilter.isHardPromo(all)) return false
        val lower = ChargeParser.fold(all)
        if (NOT_A_BANK_WORDS.containsMatchIn(lower)) return false
        if (!PromoFilter.hasStrongContext(all, lower)) return false
        return (candidates + fields.legacyBody()).any { ChargeParser.parseTransaction(it, null, true) != null }
    }

    private val NOT_A_BANK_WORDS = Regex(
        """(?<![\p{L}])(?:ваш заказ|заказ\s*(?:№|#|\d)|курьер\S*|доставк\S*|водител\S*|поездк\S*|your order|courier|delivery|your ride|your trip|driver|тапсырыс\S*|жеткізу\S*)""",
    )

    /** Null when the message is not worth keeping: not about money, or a one-time code / login notice. */
    fun missReason(text: String): MissReason? {
        if (!ChargeParser.hasMoney(text) && !ChargeParser.looksLikeTransaction(text)) return null
        if (PromoFilter.isSecurity(text) || ChargeParser.isCode(text)) return null
        return when {
            PromoFilter.isNotDone(text) || ChargeParser.isIgnoredOperation(text) -> MissReason.NOT_COMPLETED
            PromoFilter.isAdvertising(text) -> MissReason.AD
            !ChargeParser.hasMoney(text) -> MissReason.NO_AMOUNT
            else -> MissReason.NO_OPERATION
        }
    }
}

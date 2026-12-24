package app.subtrack.detection

import app.subtrack.domain.catalog.KnownService
import app.subtrack.domain.model.AmountRule
import app.subtrack.domain.model.AmountSource
import app.subtrack.domain.model.TxType

/** Every text slot of a notification, as the listener reads them from the extras. */
class NotificationFields(
    val title: String? = null,
    val text: String? = null,
    val bigText: String? = null,
    val lines: List<String> = emptyList(),
    /** MessagingStyle message texts, oldest first (as in EXTRA_MESSAGES). */
    val messages: List<String> = emptyList(),
) {
    /**
     * title, text, bigText, each line and the latest message; blank and duplicate entries removed. Older messages of
     * a conversation are history that was already processed when it arrived, so they must not be re-read (they would
     * shadow the amount-less newest message with an old amount).
     */
    fun candidates(): List<String> =
        (listOf(title, text, bigText) + lines + messages.takeLast(1))
            .mapNotNull { it?.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    /** The pre-v3 view of the notification: title + (bigText or text) + lines + messages. */
    fun legacyBody(): String =
        (listOfNotNull(bigText ?: text) + lines + messages.takeLast(1)).filter { it.isNotBlank() }.joinToString("\n")
}

sealed interface Resolution {
    /** Not a transaction (or of a type the user does not track). */
    data object None : Resolution

    /** A transaction with a known amount; [viaBalance] when the amount is the difference of two balances. */
    data class Resolved(
        val type: TxType,
        val amount: Double,
        val currency: String,
        val merchant: String?,
        val service: KnownService?,
        val viaBalance: Boolean,
        /** v4: the user's AMOUNT rule that supplied the amount of an amount-less purchase, if any. */
        val rule: AmountRule? = null,
    ) : Resolution {
        val amountSource: AmountSource
            get() = when {
                rule != null -> AmountSource.RULE
                viaBalance -> AmountSource.BALANCE
                else -> AmountSource.PARSED
            }
    }

    /** A clear purchase whose amount is unknown: store it with needsAmount and ask the user. */
    data class NeedsAmount(
        val merchant: String,
        val service: KnownService?,
        val currencyHint: String?,
    ) : Resolution
}

/**
 * v3 amount recovery (pure Kotlin): per-field parsing, then balance delta, then "needs amount".
 * Every notification that carries a balance updates [tracker], whatever the outcome.
 */
class TransactionResolver(private val tracker: BalanceTracker) {

    fun resolve(
        fields: NotificationFields,
        sourcePackage: String,
        now: Long,
        trackExpenses: Boolean = true,
        trackIncome: Boolean = true,
        rules: List<AmountRule> = emptyList(),
        /** Trusted bank app: "amount + merchant" without an operation word is an operation too. */
        bare: Boolean = false,
    ): Resolution {
        val candidates = fields.candidates()
        if (candidates.isEmpty()) return Resolution.None
        val combined = candidates.joinToString("\n")
        // Ads / security / upcoming-charge texts neither become operations nor feed the balance tracker.
        if (PromoFilter.isHardPromo(combined)) return Resolution.None
        // A merchant-only title, a card mask, a balance or a time stamp in ANY field vouches for the operation text.
        val context = candidates.any { c ->
            PromoFilter.hasCardMask(c) || PromoFilter.hasBalanceHint(PromoFilter.fold(c)) || PromoFilter.hasTimestamp(c) ||
                ChargeParser.merchantFromField(c) != null
        }

        val balance = candidates.firstNotNullOfOrNull { ChargeParser.parseBalance(it) }
        val key = BalanceTracker.key(sourcePackage, ChargeParser.extractCardMask(combined))
        val previousCurrency = tracker.lastCurrency(key) ?: tracker.lastCurrency(BalanceTracker.key(sourcePackage, null))
        val change = balance?.let { tracker.observe(key, it.value, it.currency, now) }
        val currencyHint = balance?.currency ?: previousCurrency

        fun allowed(type: TxType) = if (type == TxType.EXPENSE) trackExpenses else trackIncome

        // 1. an amount in one of the fields
        for (c in candidates) {
            val parsed = ChargeParser.parseTransaction(c, null, context) ?: continue
            if (!allowed(parsed.type)) return Resolution.None
            val merchant = parsed.merchant ?: merchantElsewhere(candidates, c)
            return Resolution.Resolved(parsed.type, parsed.amount, parsed.currency, merchant, parsed.service, viaBalance = false)
        }
        // ... or split between fields ("Оплата" in the title, "350 ₽ Магнит" in the text)
        ChargeParser.parseTransaction(fields.legacyBody(), fields.title, context)?.let { parsed ->
            if (!allowed(parsed.type)) return Resolution.None
            return Resolution.Resolved(parsed.type, parsed.amount, parsed.currency, parsed.merchant, parsed.service, viaBalance = false)
        }

        if (bare) {
            ChargeParser.parseBare(fields)?.let { parsed ->
                if (!allowed(parsed.type)) return Resolution.None
                return Resolution.Resolved(parsed.type, parsed.amount, parsed.currency, parsed.merchant, parsed.service, viaBalance = false)
            }
        }

        // 2. no amount: it must still be an operation
        val op = candidates.firstNotNullOfOrNull { ChargeParser.parseAmountless(it, null, context) }
            ?: ChargeParser.parseAmountless(combined, null, context)
            ?: return Resolution.None
        val merchant = op.merchant ?: merchantElsewhere(candidates, null)

        // 3. balance delta
        if (change != null) {
            if (change.delta == 0.0) return Resolution.None
            val type = if (change.delta < 0) TxType.EXPENSE else TxType.INCOME
            if (type == op.type) {
                if (!allowed(type)) return Resolution.None
                return Resolution.Resolved(type, change.amount, change.currency, merchant, op.service, viaBalance = true)
            }
        }

        // 4. a remembered amount for this merchant (user rule), else store it and ask
        if (op.purchase && merchant != null && trackExpenses) {
            val rule = AmountRuleMatcher.findAmount(rules, sourcePackage, RecurringRules.merchantKey(merchant))
            val ruleCurrency = rule?.currency ?: currencyHint
            if (rule?.amount != null && ruleCurrency != null) {
                return Resolution.Resolved(
                    TxType.EXPENSE, rule.amount, ruleCurrency, merchant, op.service, viaBalance = false, rule = rule,
                )
            }
            return Resolution.NeedsAmount(merchant, op.service, currencyHint)
        }
        return Resolution.None
    }

    /** A merchant carried by a field other than [exclude]: a name-only field (title) or an operation text. */
    private fun merchantElsewhere(candidates: List<String>, exclude: String?): String? {
        for (c in candidates) {
            if (c == exclude) continue
            ChargeParser.parseAmountless(c)?.merchant?.let { return it }
            ChargeParser.merchantFromField(c)?.let { return it }
        }
        return null
    }
}

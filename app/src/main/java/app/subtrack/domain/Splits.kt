package app.subtrack.domain

import app.subtrack.domain.model.ExchangeRates
import app.subtrack.domain.model.Transaction
import app.subtrack.domain.model.TxType
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Currency

/** Money in minor units, so that shares always add up to the total. */
object MinorUnits {
    fun digits(currency: String): Int =
        runCatching { Currency.getInstance(currency).defaultFractionDigits }.getOrDefault(2).coerceAtLeast(0)

    fun of(amount: Double, currency: String): Long =
        BigDecimal.valueOf(amount).movePointRight(digits(currency)).setScale(0, RoundingMode.HALF_UP).toLong()

    fun toAmount(minor: Long, currency: String): Double =
        BigDecimal.valueOf(minor).movePointLeft(digits(currency)).toDouble()

    /** One whole unit of [currency] in minor units. */
    fun unit(currency: String): Long = BigDecimal.ONE.movePointRight(digits(currency)).toLong()
}

data class Person(val id: Long, val name: String)

/** [payerId] null = I paid. [shares] are the parts of the other participants; mine is [myShareMinor]. */
data class Split(
    val id: Long = 0,
    val transactionId: Long? = null,
    val title: String,
    val currency: String,
    val totalMinor: Long,
    val myShareMinor: Long,
    val payerId: Long? = null,
    val timestamp: Long,
    val shares: Map<Long, Long>,
)

/** [amountMinor] > 0: the person paid me back; < 0: I paid them back. */
data class Settlement(
    val id: Long = 0,
    val personId: Long,
    val currency: String,
    val amountMinor: Long,
    val timestamp: Long,
    val incomeTransactionId: Long? = null,
)

object SplitMath {
    /**
     * Splits [totalMinor] into [parts] shares that add up exactly. A total in whole currency units is split in whole
     * units; the first shares (mine goes first) take the remainder.
     */
    fun equal(totalMinor: Long, parts: Int, currency: String): List<Long> {
        require(parts > 0 && totalMinor >= 0)
        val unit = MinorUnits.unit(currency)
        val step = if (totalMinor % unit == 0L && totalMinor / unit >= parts) unit else 1L
        val steps = totalMinor / step
        val base = steps / parts
        val extra = steps % parts
        return List(parts) { i -> (base + if (i < extra) 1 else 0) * step }
    }

    /** My share for custom amounts of the others, or null when a share is missing or they exceed the total. */
    fun myShare(totalMinor: Long, others: Collection<Long>): Long? {
        if (totalMinor <= 0 || others.isEmpty() || others.any { it <= 0 }) return null
        var rest = totalMinor
        for (share in others) {
            if (share > rest) return null
            rest -= share
        }
        return rest
    }
}

data class Balance(val personId: Long, val currency: String, /** > 0: they owe me; < 0: I owe them. */ val amountMinor: Long)

object DebtCalculator {
    /** Open (non-zero) balances per person and currency. */
    fun balances(splits: List<Split>, settlements: List<Settlement>): List<Balance> {
        val sums = LinkedHashMap<Pair<Long, String>, Long>()
        fun add(person: Long, currency: String, value: Long) {
            sums.merge(person to currency, value, Long::plus)
        }
        for (split in splits) {
            val payer = split.payerId
            if (payer == null) split.shares.forEach { (person, share) -> add(person, split.currency, share) }
            else add(payer, split.currency, -split.myShareMinor)
        }
        for (s in settlements) add(s.personId, s.currency, -s.amountMinor)
        return sums.filterValues { it != 0L }.map { (key, value) -> Balance(key.first, key.second, value) }
    }

    /** Signed settlement closing [requestedMinor] of [balanceMinor]; never overshoots. Null when nothing to settle. */
    fun settlementAmount(balanceMinor: Long, requestedMinor: Long): Long? {
        if (balanceMinor == 0L || requestedMinor <= 0L) return null
        val value = minOf(requestedMinor, kotlin.math.abs(balanceMinor))
        return if (balanceMinor > 0) value else -value
    }
}

/** What a person still owes / is owed across currencies, approximated in the base currency. */
data class DebtTotals(val owedToMe: Double, val iOwe: Double, val approximate: Boolean, val unconvertible: Set<String>) {
    companion object {
        fun of(balances: List<Balance>, rates: ExchangeRates, base: String): DebtTotals {
            val converter = CurrencyConverter(rates)
            var mine = 0.0
            var theirs = 0.0
            var approximate = false
            val missing = sortedSetOf<String>()
            for (b in balances) {
                val amount = MinorUnits.toAmount(b.amountMinor, b.currency)
                val value = if (b.currency == base) amount else converter.convert(amount, b.currency, base)
                    ?.also { approximate = true }
                if (value == null) {
                    missing += b.currency
                    continue
                }
                if (value > 0) mine += value else theirs -= value
            }
            return DebtTotals(mine, theirs, approximate, missing)
        }
    }
}

/**
 * How much of a bank transaction counts in spending / income totals: of an expense I split only my share, of an incoming
 * transfer that repaid a debt only what is left after the repayment.
 */
class SpendAdjustments private constructor(private val cuts: Map<Long, Cut>) {
    private data class Cut(val type: TxType, val currency: String, val cutMinor: Long, val totalMinor: Long)

    fun counted(tx: Transaction): Double {
        val cut = cuts[tx.id]?.takeIf { it.type == tx.type } ?: return tx.amount
        if (cut.currency == tx.currency) {
            return MinorUnits.toAmount((MinorUnits.of(tx.amount, tx.currency) - cut.cutMinor).coerceAtLeast(0), tx.currency)
        }
        // The currency of the operation was edited after splitting: keep the proportion.
        if (cut.totalMinor <= 0) return tx.amount
        return tx.amount * (cut.totalMinor - cut.cutMinor).coerceAtLeast(0) / cut.totalMinor
    }

    /** The counted amount of a split or repaying operation, null for an ordinary one. */
    fun countedIfSplit(tx: Transaction): Double? = counted(tx).takeIf { tx.id in cuts }

    companion object {
        val NONE = SpendAdjustments(emptyMap())

        fun of(splits: List<Split>, settlements: List<Settlement>): SpendAdjustments {
            val cuts = HashMap<Long, Cut>()
            for (split in splits) {
                val txId = split.transactionId ?: continue
                if (split.payerId != null) continue
                cuts[txId] = Cut(TxType.EXPENSE, split.currency, split.shares.values.sum(), split.totalMinor)
            }
            settlements.filter { it.incomeTransactionId != null && it.amountMinor > 0 }
                .groupBy { it.incomeTransactionId!! }
                .forEach { (txId, list) ->
                    val repaid = list.sumOf { it.amountMinor }
                    cuts[txId] = Cut(TxType.INCOME, list.first().currency, repaid, repaid)
                }
            return SpendAdjustments(cuts)
        }
    }
}

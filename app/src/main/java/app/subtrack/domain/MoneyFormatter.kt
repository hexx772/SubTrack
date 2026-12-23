package app.subtrack.domain

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

object MoneyFormatter {
    private data class Key(val currency: String, val locale: Locale, val digits: Int?)

    // NumberFormat is not thread-safe and expensive to build (it was built per call, per list
    // item, while scrolling). Cache one instance per key per thread.
    private val cache = object : ThreadLocal<HashMap<Key, NumberFormat>>() {
        override fun initialValue() = HashMap<Key, NumberFormat>()
    }

    private fun formatter(currency: String, locale: Locale, fractionDigits: Int?): NumberFormat =
        cache.get()!!.getOrPut(Key(currency, locale, fractionDigits)) { build(currency, locale, fractionDigits) }

    private fun build(currency: String, locale: Locale, fractionDigits: Int?): NumberFormat {
        val nf = NumberFormat.getCurrencyInstance(locale)
        try {
            val c = Currency.getInstance(currency)
            nf.currency = c
            val digits = fractionDigits ?: c.defaultFractionDigits.coerceAtLeast(0)
            nf.minimumFractionDigits = digits
            nf.maximumFractionDigits = digits
        } catch (_: IllegalArgumentException) {
            // unknown code: leave locale default
        }
        return nf
    }

    /**
     * App-wide rule: the fraction is shown only when it is non-zero after rounding to the
     * currency's fraction digits (599 -> "599 ₽", 1250.5 -> "1 250,50 ₽").
     */
    fun format(amount: Double, currency: String, locale: Locale = Locale.getDefault()): String =
        formatter(currency, locale, if (hasFraction(amount, currency, locale)) null else 0).format(amount)

    /** Same as [format], but amounts >= 100 never show a fraction. */
    fun formatCompact(amount: Double, currency: String, locale: Locale = Locale.getDefault()): String =
        if (kotlin.math.abs(amount) >= 100.0) formatter(currency, locale, 0).format(amount)
        else format(amount, currency, locale)

    private fun hasFraction(amount: Double, currency: String, locale: Locale): Boolean {
        if (amount.isNaN() || amount.isInfinite()) return false
        val digits = formatter(currency, locale, null).maximumFractionDigits
        if (digits <= 0) return false
        var scale = 1.0
        repeat(digits) { scale *= 10.0 }
        val scaled = kotlin.math.abs(amount) * scale
        if (scaled >= 1e15) return false
        return Math.round(scaled) % Math.round(scale) != 0L
    }
}

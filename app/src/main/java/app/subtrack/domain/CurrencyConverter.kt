package app.subtrack.domain

import app.subtrack.domain.model.ExchangeRates

class CurrencyConverter(val rates: ExchangeRates) {
    private fun rate(code: String): Double? =
        rates.rates[code.uppercase()]?.takeIf { it > 0.0 }

    fun convert(amount: Double, from: String, to: String): Double? {
        val f = rate(from) ?: return null
        val t = rate(to) ?: return null
        return amount / f * t
    }

    fun canConvert(code: String): Boolean = rate(code) != null
}

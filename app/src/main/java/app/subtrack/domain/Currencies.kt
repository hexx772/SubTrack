package app.subtrack.domain

import java.util.Currency
import java.util.Locale

data class CurrencyInfo(val code: String, val name: String, val symbol: String, val flag: String)

object Currencies {
    val popular: List<String> = listOf(
        "RUB", "USD", "EUR", "KZT", "BYN", "UAH", "GBP", "TRY", "CNY", "JPY", "INR",
        "AED", "GEL", "AMD", "UZS", "KGS", "PLN", "CHF", "CAD", "AUD", "BRL", "KRW",
    )

    /** Codes available offline; mirrors assets/default_rates.json. */
    private val bundledCodes: List<String> = listOf(
        "USD", "EUR", "GBP", "RUB", "KZT", "BYN", "UAH", "TRY", "CNY", "JPY", "INR", "AED", "GEL", "AMD",
        "UZS", "KGS", "PLN", "CHF", "CAD", "AUD", "BRL", "KRW", "AZN", "MDL", "TJS", "TMT", "CZK", "SEK",
        "NOK", "DKK", "HUF", "RON", "BGN", "RSD", "ILS", "SAR", "QAR", "KWD", "EGP", "ZAR", "NGN", "KES",
        "MAD", "MXN", "ARS", "CLP", "COP", "PEN", "NZD", "SGD", "HKD", "TWD", "THB", "VND", "IDR", "MYR",
        "PHP", "PKR", "BDT", "LKR",
    )

    private val javaCurrency: (String) -> Currency? = { code ->
        try { Currency.getInstance(code) } catch (_: IllegalArgumentException) { null }
    }

    fun all(): List<CurrencyInfo> = bundledCodes.map(::info).sortedBy { it.code }

    fun info(code: String): CurrencyInfo {
        val c = javaCurrency(code)
        return CurrencyInfo(
            code = code,
            name = c?.getDisplayName(Locale.getDefault()) ?: code,
            symbol = c?.getSymbol(Locale.getDefault()) ?: code,
            flag = flagFor(code),
        )
    }

    fun flagFor(code: String): String {
        if (code.length < 2 || !code.take(2).all { it in 'A'..'Z' }) return "💱"
        return code.take(2).map { ch ->
            String(Character.toChars(0x1F1E6 + (ch - 'A')))
        }.joinToString("")
    }

    fun defaultForLocale(locale: Locale = Locale.getDefault()): String {
        val code = try {
            Currency.getInstance(locale).currencyCode
        } catch (_: Exception) {
            null
        }
        return if (code != null && code in bundledCodes) code else "USD"
    }
}

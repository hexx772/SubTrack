package app.subtrack.data.rates

import android.content.Context
import app.subtrack.domain.model.ExchangeRates
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Bundled fallback rates from assets/default_rates.json (updatedAt = 0). */
object DefaultRates {
    private val fallback = ExchangeRates(rates = mapOf("USD" to 1.0, "EUR" to 0.86, "RUB" to 80.0), updatedAt = 0)

    fun load(context: Context): ExchangeRates = try {
        val text = context.assets.open("default_rates.json").bufferedReader().use { it.readText() }
        val obj = Json.parseToJsonElement(text).jsonObject
        val rates = (obj["rates"] as? JsonObject ?: obj).mapNotNull { (k, v) ->
            v.jsonPrimitive.doubleOrNull?.let { k.uppercase() to it }
        }.toMap() + ("USD" to 1.0)
        ExchangeRates(rates = rates, updatedAt = 0)
    } catch (_: Exception) {
        fallback
    }
}

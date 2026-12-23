package app.subtrack.data.rates

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Fetches rates per 1 USD. Primary: open.er-api.com; fallback: jsDelivr currency-api. */
object RatesApi {
    private const val PRIMARY = "https://open.er-api.com/v6/latest/USD"
    private const val FALLBACK = "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.json"

    suspend fun fetch(): Result<Map<String, Double>> = withContext(Dispatchers.IO) {
        runCatching { parsePrimary(download(PRIMARY)) }
            .recoverCatching { parseFallback(download(FALLBACK)) }
            .mapCatching { if (it.size < 5) throw IOException("Too few rates") else it }
    }

    private fun download(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.requestMethod = "GET"
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    internal fun parsePrimary(text: String): Map<String, Double> {
        val root = Json.parseToJsonElement(text).jsonObject
        if (root["result"]?.jsonPrimitive?.content != "success") throw IOException("API error")
        return numbers(root["rates"] as? JsonObject ?: throw IOException("No rates"))
    }

    internal fun parseFallback(text: String): Map<String, Double> {
        val root = Json.parseToJsonElement(text).jsonObject
        return numbers(root["usd"] as? JsonObject ?: throw IOException("No rates"))
    }

    private fun numbers(obj: JsonObject): Map<String, Double> =
        obj.mapNotNull { (k, v) ->
            v.jsonPrimitive.doubleOrNull?.takeIf { it > 0 }?.let { k.uppercase() to it }
        }.toMap() + ("USD" to 1.0)
}

package app.subtrack.data.repo

import android.content.Context
import app.subtrack.data.db.RatesCacheEntity
import app.subtrack.data.db.RatesDao
import app.subtrack.data.rates.DefaultRates
import app.subtrack.data.rates.RatesApi
import app.subtrack.domain.model.ExchangeRates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class RatesRepository(private val context: Context, private val dao: RatesDao) {
    private val serializer = MapSerializer(String.serializer(), Double.serializer())

    private val defaults: ExchangeRates by lazy { DefaultRates.load(context) }

    fun observeRates(): Flow<ExchangeRates> = dao.observe().map { toRates(it) }.flowOn(Dispatchers.Default)

    suspend fun current(): ExchangeRates = toRates(dao.get())

    suspend fun refresh(): Result<ExchangeRates> {
        val fetched = RatesApi.fetch().getOrElse { return Result.failure(it) }
        val now = System.currentTimeMillis()
        val merged = defaults.rates + fetched // keep bundled codes the API lacks
        return runCatching {
            withContext(Dispatchers.Default) { Json.encodeToString(serializer, merged) }
                .let { dao.put(RatesCacheEntity(ratesJson = it, updatedAt = now)) }
            ExchangeRates(rates = merged, updatedAt = now)
        }
    }

    private fun toRates(row: RatesCacheEntity?): ExchangeRates {
        if (row == null) return defaults
        return runCatching {
            ExchangeRates(rates = Json.decodeFromString(serializer, row.ratesJson), updatedAt = row.updatedAt)
        }.getOrDefault(defaults)
    }
}

package app.subtrack.domain

import app.subtrack.domain.model.ExchangeRates
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.Transaction
import app.subtrack.domain.model.TxSource
import app.subtrack.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class SpendingCalculatorTest {
    private val zone = ZoneId.of("UTC")
    private val dec = YearMonth.of(2025, 12)

    // 1 USD = 100 RUB, 1 USD = 0.9 EUR
    private val rates = ExchangeRates(base = "USD", rates = mapOf("USD" to 1.0, "RUB" to 100.0, "EUR" to 0.9), updatedAt = 0)

    private fun millis(y: Int, m: Int, d: Int, h: Int = 12) =
        LocalDate.of(y, m, d).atTime(h, 0).atZone(zone).toInstant().toEpochMilli()

    private fun tx(
        amount: Double, currency: String = "RUB", type: TxType = TxType.EXPENSE, category: SpendCategory = SpendCategory.OTHER,
        merchant: String = "Shop", day: Int = 10, month: Int = 12, hour: Int = 12,
    ) = Transaction(
        type = type, amount = amount, currency = currency, merchant = merchant, category = category,
        timestamp = millis(2025, month, day, hour), source = TxSource.MANUAL,
    )

    private fun calc(txs: List<Transaction>, base: String = "RUB", includeIncome: Boolean = true) =
        SpendingCalculator.month(txs, dec, rates, base, zone, includeIncome)

    @Test fun empty_month_has_zero_filled_days() {
        val r = calc(emptyList())
        assertEquals(0.0, r.expenseTotal, 0.0)
        assertEquals(31, r.byDay.size)
        assertEquals(LocalDate.of(2025, 12, 1), r.byDay.first().first)
        assertEquals(LocalDate.of(2025, 12, 31), r.byDay.last().first)
        assertTrue(r.byDay.all { it.second == 0.0 })
        assertTrue(r.byCategory.isEmpty() && r.topMerchants.isEmpty())
    }

    @Test fun short_month_has_28_days() {
        val r = SpendingCalculator.month(emptyList(), YearMonth.of(2025, 2), rates, "RUB", zone)
        assertEquals(28, r.byDay.size)
    }

    @Test fun converts_foreign_currency_to_base() {
        val r = calc(listOf(tx(500.0), tx(10.0, "USD")))
        assertEquals(500.0 + 1000.0, r.expenseTotal, 0.001)
        assertEquals("RUB", r.baseCurrency)
    }

    @Test fun converts_into_other_base() {
        val r = calc(listOf(tx(1000.0)), base = "USD")
        assertEquals(10.0, r.expenseTotal, 0.001)
    }

    @Test fun unconvertible_currency_is_reported_and_skipped() {
        val r = calc(listOf(tx(500.0), tx(70.0, "XYZ")))
        assertEquals(500.0, r.expenseTotal, 0.001)
        assertEquals(setOf("XYZ"), r.unconvertibleCurrencies)
    }

    @Test fun groups_by_category_descending() {
        val r = calc(listOf(
            tx(100.0, category = SpendCategory.CAFES),
            tx(900.0, category = SpendCategory.GROCERIES),
            tx(300.0, category = SpendCategory.CAFES),
        ))
        assertEquals(listOf(SpendCategory.GROCERIES to 900.0, SpendCategory.CAFES to 400.0), r.byCategory)
    }

    @Test fun income_is_excluded_from_expense_aggregates() {
        val r = calc(listOf(tx(100.0, category = SpendCategory.CAFES), tx(5000.0, type = TxType.INCOME, category = SpendCategory.SALARY)))
        assertEquals(100.0, r.expenseTotal, 0.001)
        assertEquals(5000.0, r.incomeTotal, 0.001)
        assertEquals(1, r.byCategory.size)
        assertEquals(100.0, r.byDay.sumOf { it.second }, 0.001)
    }

    @Test fun income_toggle_off_zeroes_income() {
        val r = calc(listOf(tx(100.0), tx(5000.0, type = TxType.INCOME)), includeIncome = false)
        assertEquals(0.0, r.incomeTotal, 0.0)
        assertEquals(100.0, r.expenseTotal, 0.001)
    }

    @Test fun income_toggle_off_ignores_unconvertible_income() {
        val r = calc(listOf(tx(5.0, "XYZ", type = TxType.INCOME)), includeIncome = false)
        assertTrue(r.unconvertibleCurrencies.isEmpty())
    }

    @Test fun day_fill_places_amounts_on_their_days() {
        val r = calc(listOf(tx(100.0, day = 3), tx(50.0, day = 3, hour = 20), tx(70.0, day = 31)))
        val byDay = r.byDay.toMap()
        assertEquals(150.0, byDay.getValue(LocalDate.of(2025, 12, 3)), 0.001)
        assertEquals(70.0, byDay.getValue(LocalDate.of(2025, 12, 31)), 0.001)
        assertEquals(0.0, byDay.getValue(LocalDate.of(2025, 12, 4)), 0.0)
    }

    @Test fun transactions_of_other_months_are_ignored() {
        val r = calc(listOf(tx(100.0, month = 11, day = 30), tx(200.0, month = 12, day = 1), tx(400.0, month = 12, day = 31, hour = 23)))
        assertEquals(600.0, r.expenseTotal, 0.001)
    }

    @Test fun month_boundary_respects_zone() {
        val moscow = ZoneId.of("Europe/Moscow")
        // 2025-11-30 22:00 UTC == 2025-12-01 01:00 Moscow
        val t = Transaction(type = TxType.EXPENSE, amount = 100.0, currency = "RUB", merchant = "X", category = SpendCategory.OTHER,
            timestamp = LocalDate.of(2025, 11, 30).atTime(22, 0).atZone(zone).toInstant().toEpochMilli(), source = TxSource.MANUAL)
        assertEquals(100.0, SpendingCalculator.month(listOf(t), dec, rates, "RUB", moscow).expenseTotal, 0.001)
        assertEquals(0.0, SpendingCalculator.month(listOf(t), dec, rates, "RUB", zone).expenseTotal, 0.001)
    }

    @Test fun top_merchants_group_case_insensitively_and_cap_at_five() {
        val txs = listOf(
            tx(100.0, merchant = "Пятёрочка"), tx(200.0, merchant = "пятёрочка"),
            tx(50.0, merchant = "A"), tx(60.0, merchant = "B"), tx(70.0, merchant = "C"), tx(80.0, merchant = "D"), tx(90.0, merchant = "E"),
        )
        val r = calc(txs)
        assertEquals(5, r.topMerchants.size)
        assertEquals("Пятёрочка" to 300.0, r.topMerchants.first())
        assertEquals(listOf("Пятёрочка", "E", "D", "C", "B"), r.topMerchants.map { it.first })
    }

    @Test fun blank_merchant_is_not_in_top_list() {
        val r = calc(listOf(tx(100.0, merchant = "  ")))
        assertTrue(r.topMerchants.isEmpty())
        assertEquals(100.0, r.expenseTotal, 0.001)
    }
}

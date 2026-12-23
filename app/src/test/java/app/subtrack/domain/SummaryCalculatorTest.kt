package app.subtrack.domain

import app.subtrack.domain.model.BillingCycle
import app.subtrack.domain.model.Category
import app.subtrack.domain.model.ExchangeRates
import app.subtrack.domain.model.PeriodUnit
import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.SubscriptionStatus
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryCalculatorTest {
    private val rates = ExchangeRates(rates = mapOf("USD" to 1.0, "RUB" to 80.0), updatedAt = 0)
    private val today = LocalDate.of(2025, 1, 10)

    private fun sub(
        name: String, price: Double, cur: String, start: LocalDate,
        cycle: BillingCycle = BillingCycle(), status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
        cat: Category = Category.OTHER,
    ) = Subscription(name = name, price = price, currency = cur, startDate = start, color = 0, cycle = cycle, status = status, category = cat)

    @Test fun totalsAndOrdering() {
        val subs = listOf(
            sub("a", 10.0, "USD", LocalDate.of(2024, 12, 20), cat = Category.VIDEO),
            sub("b", 800.0, "RUB", LocalDate.of(2024, 12, 12), cat = Category.MUSIC),
            sub("y", 120.0, "USD", LocalDate.of(2024, 6, 1), BillingCycle(1, PeriodUnit.YEAR), cat = Category.VIDEO),
            sub("p", 5.0, "USD", LocalDate.of(2024, 12, 1), status = SubscriptionStatus.PAUSED),
            sub("c", 5.0, "USD", LocalDate.of(2024, 12, 1), status = SubscriptionStatus.CANCELLED),
        )
        val s = SummaryCalculator.build(subs, rates, "USD", today)
        assertEquals(30.0, s.monthlyTotal, 1e-9)
        assertEquals(360.0, s.yearlyTotal, 1e-9)
        assertEquals(3, s.activeCount)
        assertEquals(listOf("b", "a", "y", "p", "c"), s.items.map { it.sub.name })
        assertEquals(listOf("b", "a"), s.upcoming.map { it.sub.name })
        assertEquals(Category.VIDEO, s.byCategory.first().first)
        assertEquals(20.0, s.byCategory.first().second, 1e-9)
    }

    @Test fun unconvertible() {
        val s = SummaryCalculator.build(listOf(sub("x", 5.0, "XXX", today)), rates, "USD", today)
        assertEquals(setOf("XXX"), s.unconvertibleCurrencies)
        assertEquals(0.0, s.monthlyTotal, 1e-9)
        assertTrue(s.items.single().priceInBase == null)
    }
}

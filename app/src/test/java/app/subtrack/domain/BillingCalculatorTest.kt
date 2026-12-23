package app.subtrack.domain

import app.subtrack.domain.model.BillingCycle
import app.subtrack.domain.model.PeriodUnit
import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.SubscriptionStatus
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BillingCalculatorTest {
    private fun sub(
        start: LocalDate,
        cycle: BillingCycle = BillingCycle(),
        trial: Boolean = false,
        trialEnd: LocalDate? = null,
        status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
    ) = Subscription(
        name = "T", price = 10.0, currency = "USD", cycle = cycle, startDate = start, color = 0,
        isTrial = trial, trialEndDate = trialEnd, status = status,
    )

    @Test fun monthEndAnchoring() {
        val s = sub(LocalDate.of(2025, 1, 31))
        assertEquals(LocalDate.of(2025, 2, 28), BillingCalculator.nextPaymentDate(s, LocalDate.of(2025, 2, 1)))
        assertEquals(LocalDate.of(2025, 3, 31), BillingCalculator.nextPaymentDate(s, LocalDate.of(2025, 3, 1)))
        assertEquals(LocalDate.of(2025, 4, 30), BillingCalculator.nextPaymentDate(s, LocalDate.of(2025, 4, 1)))
    }

    @Test fun todayCountsAsPayment() {
        val s = sub(LocalDate.of(2025, 1, 15))
        assertEquals(LocalDate.of(2025, 5, 15), BillingCalculator.nextPaymentDate(s, LocalDate.of(2025, 5, 15)))
    }

    @Test fun futureStartReturnsStart() {
        val s = sub(LocalDate.of(2030, 1, 1))
        assertEquals(LocalDate.of(2030, 1, 1), BillingCalculator.nextPaymentDate(s, LocalDate.of(2025, 5, 15)))
    }

    @Test fun yearly() {
        val s = sub(LocalDate.of(2024, 2, 29), BillingCycle(1, PeriodUnit.YEAR))
        assertEquals(LocalDate.of(2025, 2, 28), BillingCalculator.nextPaymentDate(s, LocalDate.of(2025, 1, 1)))
        assertEquals(LocalDate.of(2028, 2, 29), BillingCalculator.nextPaymentDate(s, LocalDate.of(2027, 3, 1)))
    }

    @Test fun weekly() {
        val s = sub(LocalDate.of(2025, 1, 1), BillingCycle(2, PeriodUnit.WEEK))
        assertEquals(LocalDate.of(2025, 1, 29), BillingCalculator.nextPaymentDate(s, LocalDate.of(2025, 1, 16)))
    }

    @Test fun trialReturnsTrialEnd() {
        val s = sub(LocalDate.of(2025, 1, 1), trial = true, trialEnd = LocalDate.of(2025, 1, 8))
        assertEquals(LocalDate.of(2025, 1, 8), BillingCalculator.nextPaymentDate(s, LocalDate.of(2025, 1, 3)))
        assertEquals(LocalDate.of(2025, 2, 1), BillingCalculator.nextPaymentDate(s, LocalDate.of(2025, 1, 9)))
    }

    @Test fun paymentsBetweenInclusive() {
        val s = sub(LocalDate.of(2025, 1, 31))
        val list = BillingCalculator.paymentsBetween(s, LocalDate.of(2025, 1, 31), LocalDate.of(2025, 4, 30))
        assertEquals(listOf(LocalDate.of(2025, 1, 31), LocalDate.of(2025, 2, 28), LocalDate.of(2025, 3, 31), LocalDate.of(2025, 4, 30)), list)
    }

    @Test fun pausedHasNoPayments() {
        val s = sub(LocalDate.of(2025, 1, 1), status = SubscriptionStatus.PAUSED)
        assertTrue(BillingCalculator.paymentsBetween(s, LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31)).isEmpty())
    }

    @Test fun costs() {
        assertEquals(10.0, BillingCalculator.monthlyCost(10.0, BillingCycle()), 1e-9)
        assertEquals(10.0, BillingCalculator.monthlyCost(30.0, BillingCycle(3, PeriodUnit.MONTH)), 1e-9)
        assertEquals(10.0, BillingCalculator.monthlyCost(120.0, BillingCycle(1, PeriodUnit.YEAR)), 1e-9)
        assertEquals(4.348125, BillingCalculator.monthlyCost(1.0, BillingCycle(1, PeriodUnit.WEEK)), 1e-9)
        assertEquals(120.0, BillingCalculator.yearlyCost(10.0, BillingCycle()), 1e-9)
    }

    @Test fun daysUntil() {
        assertEquals(5L, BillingCalculator.daysUntil(LocalDate.of(2025, 1, 6), LocalDate.of(2025, 1, 1)))
    }
}

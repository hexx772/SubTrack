package app.subtrack.domain

import app.subtrack.domain.model.ExchangeRates
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.SubscriptionStatus
import app.subtrack.domain.model.Transaction
import app.subtrack.domain.model.TxSource
import app.subtrack.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class ReminderAndYearTest {
    private val payment = LocalDate.of(2026, 12, 23)

    private fun sub(lead: Int = 2, status: SubscriptionStatus = SubscriptionStatus.ACTIVE, currency: String = "KZT") =
        Subscription(
            id = 1, name = "Netflix", price = 1000.0, currency = currency, startDate = payment,
            color = 0, remindDaysBefore = lead, status = status,
        )

    private fun due(today: LocalDate, sent: Set<String> = emptySet(), s: Subscription = sub()) =
        ReminderPlanner.due(listOf(s), today, sent)

    @Test
    fun firesOncePerPaymentAndLeadTime() {
        val first = due(payment.minusDays(2)).single()
        assertTrue(due(payment.minusDays(2), setOf(first.key)).isEmpty())
        assertTrue(due(payment.minusDays(1), setOf(first.key)).isEmpty())
        // the day of payment has its own reminder
        assertEquals(0, due(payment, setOf(first.key)).single().daysLeft)
    }

    @Test
    fun catchesUpAfterAMissedDay() {
        assertEquals(1, due(payment.minusDays(1)).single().daysLeft)
        assertTrue(due(payment.minusDays(3)).isEmpty())
    }

    @Test
    fun noReminderWhenOffOrNotActive() {
        assertTrue(due(payment, s = sub(lead = -1)).isEmpty())
        assertTrue(due(payment, s = sub(status = SubscriptionStatus.CANCELLED)).isEmpty())
    }

    @Test
    fun oldKeysArePruned() {
        val keys = setOf(ReminderPlanner.key(1, payment, 2), ReminderPlanner.key(1, payment.minusMonths(1), 2), "junk")
        assertEquals(setOf(ReminderPlanner.key(1, payment, 2)), ReminderPlanner.prune(keys, payment))
    }

    @Test
    fun remindLaterNeverPassesThePaymentDate() {
        fun at(day: LocalDate, hour: Int) = ReminderPlanner.snoozeTime(day.atTime(hour, 0), payment)
        assertEquals(LocalDateTime.of(2026, 12, 22, 19, 0), at(payment.minusDays(1), 10))
        assertEquals(LocalDateTime.of(2026, 12, 23, 10, 0), at(payment.minusDays(1), 20))
        assertEquals(LocalDateTime.of(2026, 12, 23, 19, 0), at(payment, 10))
        assertNull(at(payment, 20))
        assertNull(at(payment.plusDays(1), 9))
    }

    @Test
    fun yearRecapSeparatesForecastFromPaid() {
        val rates = ExchangeRates(rates = mapOf("USD" to 1.0, "KZT" to 500.0), updatedAt = 0)
        val summary = SummaryCalculator.build(
            listOf(sub(), sub(currency = "XXX").copy(id = 2), sub(status = SubscriptionStatus.PAUSED).copy(id = 3)),
            rates, "KZT", payment.minusDays(1),
        )
        fun tx(id: Long, date: LocalDate, category: SpendCategory) = Transaction(
            id = id, type = TxType.EXPENSE, amount = 400.0, currency = "KZT", merchant = "m", category = category,
            timestamp = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(), source = TxSource.MANUAL,
        )
        val recap = YearRecap.build(
            summary,
            listOf(
                tx(1, payment, SpendCategory.SUBSCRIPTIONS),
                tx(2, payment, SpendCategory.CAFES),
                tx(3, payment.minusYears(1), SpendCategory.SUBSCRIPTIONS),
            ),
            SpendAdjustments.NONE, rates, 2026, ZoneOffset.UTC,
        )
        assertEquals(12_000.0, recap.forecastYear, 0.001)
        assertEquals(1000.0, recap.forecastMonth, 0.001)
        assertEquals(400.0, recap.paidSubscriptions, 0.001)
        assertEquals(1, recap.paidCount)
        assertEquals(800.0, recap.spentTotal, 0.001)
        assertEquals(listOf(12_000.0), recap.top.map { it.perYear })
        assertEquals(setOf("XXX"), recap.unconvertible)
    }
}

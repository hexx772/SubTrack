package app.subtrack.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecurringRulesTest {
    private val day = RecurringRules.DAY_MS
    private val t0 = 1_700_000_000_000L

    private fun rec(merchant: String, amount: Double, daysFromT0: Long, currency: String = "RUB") =
        ChargeRecord(RecurringRules.merchantKey(merchant), amount, currency, t0 + daysFromT0 * day)

    @Test
    fun merchant_key_ignores_case_punctuation_and_domain() {
        assertEquals(RecurringRules.merchantKey("Netflix"), RecurringRules.merchantKey("NETFLIX.COM"))
        assertEquals(RecurringRules.merchantKey("Yandex Plus"), RecurringRules.merchantKey("YANDEX*PLUS"))
    }

    @Test
    fun monthly_repeat_with_similar_amount_is_recurring() {
        val history = listOf(rec("Megafon TV", 299.0, 0))
        assertTrue(RecurringRules.isRecurring(history, rec("Megafon TV", 305.0, 30)))
    }

    @Test
    fun yearly_repeat_is_recurring() {
        val history = listOf(rec("Some Cloud", 1990.0, 0))
        assertTrue(RecurringRules.isRecurring(history, rec("Some Cloud", 1990.0, 365)))
    }

    @Test
    fun short_interval_is_not_recurring() {
        val history = listOf(rec("Cafe", 299.0, 0))
        assertFalse(RecurringRules.isRecurring(history, rec("Cafe", 299.0, 10)))
    }

    @Test
    fun odd_interval_is_not_recurring() {
        val history = listOf(rec("Cafe", 299.0, 0))
        assertFalse(RecurringRules.isRecurring(history, rec("Cafe", 299.0, 100)))
    }

    @Test
    fun amount_outside_tolerance_is_not_recurring() {
        val history = listOf(rec("Cafe", 299.0, 0))
        assertFalse(RecurringRules.isRecurring(history, rec("Cafe", 450.0, 30)))
    }

    @Test
    fun different_merchant_or_currency_is_not_recurring() {
        val history = listOf(rec("Cafe", 299.0, 0))
        assertFalse(RecurringRules.isRecurring(history, rec("Bakery", 299.0, 30)))
        assertFalse(RecurringRules.isRecurring(history, rec("Cafe", 299.0, 30, currency = "USD")))
    }

    @Test
    fun interval_boundaries() {
        val history = listOf(rec("Gym", 1000.0, 0))
        assertTrue(RecurringRules.isRecurring(history, rec("Gym", 1000.0, 26)))
        assertTrue(RecurringRules.isRecurring(history, rec("Gym", 1000.0, 35)))
        assertFalse(RecurringRules.isRecurring(history, rec("Gym", 1000.0, 25)))
        assertFalse(RecurringRules.isRecurring(history, rec("Gym", 1000.0, 36)))
    }

    @Test
    fun append_skips_same_day_duplicates() {
        val first = rec("Gym", 1000.0, 0)
        val result = RecurringRules.append(listOf(first), first.copy(timestamp = first.timestamp + 1000))
        assertEquals(1, result.size)
    }

    @Test
    fun append_drops_entries_older_than_400_days() {
        val old = rec("Old", 100.0, 0)
        val fresh = rec("New", 100.0, 401)
        val result = RecurringRules.append(listOf(old), fresh)
        assertEquals(listOf(fresh), result)
    }

    @Test
    fun append_caps_history_at_200_entries() {
        var history = emptyList<ChargeRecord>()
        for (i in 0 until 250) {
            history = RecurringRules.append(history, rec("M$i", 10.0 + i, i.toLong() / 2))
        }
        assertEquals(RecurringRules.MAX_ENTRIES, history.size)
        assertEquals(history.sortedBy { it.timestamp }, history)
    }
}

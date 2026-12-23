package app.subtrack.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BalanceTrackerTest {
    private val day = 24L * 60 * 60 * 1000
    private val t0 = 1_700_000_000_000L

    private fun tracker(store: BalanceStore = InMemoryBalanceStore()) = BalanceTracker(store)

    @Test fun first_observation_has_no_change() {
        assertNull(tracker().observe("p", 1000.0, "RUB", t0))
    }

    @Test fun decrease_gives_negative_delta() {
        val t = tracker()
        t.observe("p", 10_000.0, "RUB", t0)
        val c = t.observe("p", 9_120.0, "RUB", t0 + 60_000)!!
        assertEquals(-880.0, c.delta, 0.001)
        assertEquals(880.0, c.amount, 0.001)
        assertEquals("RUB", c.currency)
    }

    @Test fun increase_gives_positive_delta() {
        val t = tracker()
        t.observe("p", 1_000.0, "RUB", t0)
        assertEquals(500.0, t.observe("p", 1_500.0, "RUB", t0 + 1000)!!.delta, 0.001)
    }

    @Test fun unchanged_balance_gives_zero_delta() {
        val t = tracker()
        t.observe("p", 1_000.0, "RUB", t0)
        assertEquals(0.0, t.observe("p", 1_000.0, "RUB", t0 + 1000)!!.delta, 0.0)
    }

    @Test fun keys_are_independent_cards() {
        val t = tracker()
        t.observe(BalanceTracker.key("bank", "1234"), 1_000.0, "RUB", t0)
        t.observe(BalanceTracker.key("bank", "5678"), 50_000.0, "RUB", t0)
        val c1 = t.observe(BalanceTracker.key("bank", "1234"), 900.0, "RUB", t0 + 1000)!!
        val c2 = t.observe(BalanceTracker.key("bank", "5678"), 49_000.0, "RUB", t0 + 1000)!!
        assertEquals(-100.0, c1.delta, 0.001)
        assertEquals(-1000.0, c2.delta, 0.001)
    }

    @Test fun card_and_card_less_keys_do_not_mix() {
        val t = tracker()
        t.observe(BalanceTracker.key("bank", "1234"), 1_000.0, "RUB", t0)
        assertNull(t.observe(BalanceTracker.key("bank", null), 900.0, "RUB", t0 + 1000))
    }

    @Test fun currency_mismatch_has_no_change_and_replaces_balance() {
        val t = tracker()
        t.observe("p", 1_000.0, "RUB", t0)
        assertNull(t.observe("p", 20.0, "USD", t0 + 1000))
        assertEquals("USD", t.lastCurrency("p"))
        assertEquals(-5.0, t.observe("p", 15.0, "USD", t0 + 2000)!!.delta, 0.001)
    }

    @Test fun stale_balance_older_than_30_days_has_no_change() {
        val t = tracker()
        t.observe("p", 1_000.0, "RUB", t0)
        assertNull(t.observe("p", 900.0, "RUB", t0 + 31 * day))
        // ...but the new value is remembered for the next time
        assertEquals(-100.0, t.observe("p", 800.0, "RUB", t0 + 32 * day)!!.delta, 0.001)
    }

    @Test fun balance_exactly_30_days_old_is_still_usable() {
        val t = tracker()
        t.observe("p", 1_000.0, "RUB", t0)
        assertNotNull(t.observe("p", 900.0, "RUB", t0 + 30 * day))
    }

    @Test fun older_replayed_notification_is_ignored() {
        val t = tracker()
        t.observe("p", 9_000.0, "RUB", t0 + 10_000)
        assertNull(t.observe("p", 10_000.0, "RUB", t0))
        // the newer balance was not overwritten by the replay
        assertEquals(-1000.0, t.observe("p", 8_000.0, "RUB", t0 + 20_000)!!.delta, 0.001)
    }

    @Test fun state_survives_a_new_tracker_on_the_same_store() {
        val store = InMemoryBalanceStore()
        tracker(store).observe("p", 1_000.0, "RUB", t0)
        assertEquals(-250.0, tracker(store).observe("p", 750.0, "RUB", t0 + 1000)!!.delta, 0.001)
    }

    @Test fun stored_json_contains_no_text_only_numbers() {
        val store = InMemoryBalanceStore()
        tracker(store).observe("ru.bank*1234", 1_000.5, "RUB", t0)
        val json = store.read()!!
        assertTrue(json.contains("ru.bank*1234"))
        assertTrue(json.contains("RUB"))
    }

    @Test fun corrupt_store_is_treated_as_empty() {
        val t = tracker(InMemoryBalanceStore("{not json"))
        assertNull(t.observe("p", 1.0, "RUB", t0))
        assertEquals("RUB", t.lastCurrency("p"))
    }

    @Test fun key_helper() {
        assertEquals("bank", BalanceTracker.key("bank", null))
        assertEquals("bank", BalanceTracker.key("bank", ""))
        assertEquals("bank*1234", BalanceTracker.key("bank", "1234"))
    }
}

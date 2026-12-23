package app.subtrack.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepostDedupeTest {
    private val min = 60_000L
    private val t0 = 1_700_000_000_000L
    private val pkg = "com.google.android.apps.messaging"
    private val text = "Покупка 3 500 ₸, MAGNUM"

    private fun hash(at: Long) = TransactionHash.compute(text, pkg, at)

    @Test fun explicit_prefers_message_time_then_when() {
        assertEquals(5L, EventTime.explicit(9, 5))
        assertEquals(9L, EventTime.explicit(9, null))
        assertEquals(9L, EventTime.explicit(9, 0))
        assertEquals(0L, EventTime.explicit(0, null))
    }

    @Test fun resolve_falls_back_to_post_time_then_now() {
        assertEquals(7L, EventTime.resolve(7, 3, 1))
        assertEquals(3L, EventTime.resolve(0, 3, 1))
        assertEquals(1L, EventTime.resolve(0, 0, 1))
    }

    @Test fun old_event_time_is_stale_unset_is_not() {
        assertTrue(EventTime.isStale(t0, t0 + 16 * min))
        assertFalse(EventTime.isStale(t0, t0 + 10 * min))
        assertFalse(EventTime.isStale(0, t0))
    }

    @Test fun repost_ten_minutes_later_keeps_event_time_and_hash_so_it_is_ignored() {
        // the re-post carries the original event time: same hash and same timestamp
        assertEquals(hash(t0), hash(t0))
        assertTrue(TransactionDedupe.isDuplicate(t0, pkg, hash(t0), "Magnum", "s", t0, pkg, hash(t0), "Magnum", "s"))
    }

    @Test fun repost_with_a_different_hash_but_same_text_within_two_minutes_is_ignored() {
        assertTrue(TransactionDedupe.isDuplicate(t0, pkg, "a", "Magnum", "s", t0 + 90_000, pkg, "b", "Magnum", "s"))
    }

    @Test fun two_real_purchases_five_minutes_apart_are_both_kept() {
        assertFalse(TransactionDedupe.isDuplicate(t0, pkg, hash(t0), "Magnum", "s", t0 + 5 * min, pkg, hash(t0 + 5 * min), "Magnum", "s"))
    }

    @Test fun same_amount_other_app_within_three_minutes_is_a_duplicate() {
        assertTrue(TransactionDedupe.isDuplicate(t0, "kz.kaspi.mobile", "a", "Magnum", "s", t0 + 2 * min, pkg, "b", "Magnum", "s"))
        assertFalse(TransactionDedupe.isDuplicate(t0, "kz.kaspi.mobile", "a", "Magnum", "s", t0 + 4 * min, pkg, "b", "Magnum", "s"))
    }

    @Test fun different_merchants_same_amount_ninety_seconds_apart_are_kept() {
        assertFalse(TransactionDedupe.isDuplicate(t0, pkg, "a", "Magnum", "s1", t0 + 90_000, pkg, "b", "Spar", "s2"))
    }
}

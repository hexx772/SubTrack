package app.subtrack.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionHashTest {
    private val t0 = 1_700_000_000_000L

    @Test fun same_text_same_minute_same_hash() =
        assertEquals(TransactionHash.compute("Покупка 100р", "a", t0), TransactionHash.compute("Покупка 100р", "a", t0 + 30_000 - (t0 % 60_000)))

    @Test fun whitespace_and_case_are_normalized() =
        assertEquals(TransactionHash.compute("Покупка  100Р\nПятёрочка", "a", t0), TransactionHash.compute("покупка 100р пятерочка", "a", t0))

    @Test fun other_minute_other_hash() =
        assertNotEquals(TransactionHash.compute("x", "a", t0), TransactionHash.compute("x", "a", t0 + 120_000))

    @Test fun other_package_other_hash() =
        assertNotEquals(TransactionHash.compute("x", "a", t0), TransactionHash.compute("x", "b", t0))

    @Test fun hash_is_64_hex_chars() {
        val h = TransactionHash.compute("x", "a", t0)
        assertEquals(64, h.length)
        assertTrue(h.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test fun payment_sources_gate_transactions() {
        assertTrue(PaymentSources.isTransactionSource("ru.sberbankmobile"))
        assertTrue(PaymentSources.isTransactionSource("com.google.android.apps.messaging"))
        assertTrue(!PaymentSources.isTransactionSource("org.telegram.messenger"))
        assertTrue(!PaymentSources.isTransactionSource("com.android.vending"))
        assertTrue(!PaymentSources.isTransactionSource("com.google.android.gm"))
    }
}

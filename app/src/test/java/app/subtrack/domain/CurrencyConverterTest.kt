package app.subtrack.domain

import app.subtrack.domain.model.ExchangeRates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrencyConverterTest {
    private val conv = CurrencyConverter(ExchangeRates(rates = mapOf("USD" to 1.0, "EUR" to 0.8, "RUB" to 80.0), updatedAt = 0))

    @Test fun convertsViaUsd() {
        assertEquals(80.0, conv.convert(1.0, "USD", "RUB")!!, 1e-9)
        assertEquals(1.0, conv.convert(80.0, "RUB", "USD")!!, 1e-9)
        assertEquals(1.0, conv.convert(100.0, "RUB", "EUR")!!, 1e-9)
    }

    @Test fun unknownIsNull() {
        assertNull(conv.convert(1.0, "XXX", "USD"))
        assertNull(conv.convert(1.0, "USD", "XXX"))
    }

    @Test fun canConvert() {
        assertTrue(conv.canConvert("eur"))
        assertFalse(conv.canConvert("ZZZ"))
        assertNotNull(conv.convert(5.0, "EUR", "EUR"))
    }
}

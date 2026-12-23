package app.subtrack.domain

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyFormatterTest {
    private val ru = Locale("ru", "RU")
    private val en = Locale.US

    private fun norm(s: String) = s.replace(' ', ' ').replace(' ', ' ')

    @Test fun wholeAmountHasNoFraction() {
        assertEquals("599 ₽", norm(MoneyFormatter.format(599.0, "RUB", ru)))
        assertEquals("2 500 ₽", norm(MoneyFormatter.format(2500.0, "RUB", ru)))
    }

    @Test fun nonZeroFractionKeepsTwoDigits() {
        assertEquals("1 250,50 ₽", norm(MoneyFormatter.format(1250.5, "RUB", ru)))
        assertEquals("15,49 \$", norm(MoneyFormatter.format(15.49, "USD", ru)))
    }

    @Test fun roundingToWholeDropsFraction() {
        assertEquals("100 ₽", norm(MoneyFormatter.format(99.996, "RUB", ru)))
        assertEquals("100 ₽", norm(MoneyFormatter.format(100.004, "RUB", ru)))
    }

    @Test fun usdEnglish() {
        assertEquals("\$15", MoneyFormatter.format(15.0, "USD", en))
        assertEquals("\$15.49", MoneyFormatter.format(15.49, "USD", en))
    }

    @Test fun compactDropsFractionFromHundred() {
        assertEquals("1 300 ₽", norm(MoneyFormatter.formatCompact(1300.4, "RUB", ru)))
        assertEquals("778 ₽", norm(MoneyFormatter.formatCompact(777.6, "RUB", ru)))
        assertEquals("100 ₽", norm(MoneyFormatter.formatCompact(100.4, "RUB", ru)))
    }

    @Test fun compactBelowHundredFollowsFormat() {
        assertEquals("99,50 ₽", norm(MoneyFormatter.formatCompact(99.5, "RUB", ru)))
        assertEquals("77 ₽", norm(MoneyFormatter.formatCompact(77.0, "RUB", ru)))
        assertEquals("-5,50 ₽", norm(MoneyFormatter.formatCompact(-5.5, "RUB", ru)).replace('−', '-'))
    }

    @Test fun zeroAndNegative() {
        assertEquals("0 ₽", norm(MoneyFormatter.format(0.0, "RUB", ru)))
        assertEquals("-5,50 ₽", norm(MoneyFormatter.format(-5.5, "RUB", ru)).replace('−', '-'))
    }
}

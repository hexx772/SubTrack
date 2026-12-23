package app.subtrack.domain

import app.subtrack.domain.model.ExchangeRates
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.Transaction
import app.subtrack.domain.model.TxSource
import app.subtrack.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class SharedExpensesTest {
    private val rates = ExchangeRates(rates = mapOf("USD" to 1.0, "KZT" to 500.0), updatedAt = 0)
    private val month = YearMonth.of(2026, 12)
    private val time = LocalDate.of(2026, 12, 10).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun tx(id: Long, type: TxType, amount: Double, currency: String = "KZT") = Transaction(
        id = id, type = type, amount = amount, currency = currency, merchant = "Cafe $id",
        category = if (type == TxType.EXPENSE) SpendCategory.CAFES else SpendCategory.INCOME_TRANSFER,
        timestamp = time, source = TxSource.MANUAL,
    )

    private fun split(
        id: Long, total: Long, mine: Long, shares: Map<Long, Long>,
        txId: Long? = null, payer: Long? = null, currency: String = "KZT",
    ) = Split(id, txId, "Dinner", currency, total, mine, payer, time, shares)

    private fun month(txs: List<Transaction>, adjustments: SpendAdjustments) =
        SpendingCalculator.month(txs, month, rates, "KZT", ZoneOffset.UTC, adjustments = adjustments)

    @Test
    fun equalSplitAddsUpAndIRoundInWholeUnits() {
        // 10 000 ₸ between three: whole tenge, the first share (mine) takes the remainder
        assertEquals(listOf(333_400L, 333_300L, 333_300L), SplitMath.equal(1_000_000, 3, "KZT"))
        // a total with tiyn is split to the tiyn
        assertEquals(listOf(34L, 33L, 33L), SplitMath.equal(100, 3, "KZT"))
        for (total in listOf(1L, 99L, 100L, 100_001L, 999_999_900L)) {
            for (parts in 1..7) assertEquals(total, SplitMath.equal(total, parts, "KZT").sum())
        }
    }

    @Test
    fun minorUnitsFollowTheCurrency() {
        assertEquals(1999L, MinorUnits.of(19.99, "USD"))
        assertEquals(1500L, MinorUnits.of(1500.0, "JPY"))
        assertEquals(19.99, MinorUnits.toAmount(1999, "USD"), 0.0)
    }

    @Test
    fun customSplitIsValidated() {
        assertEquals(400L, SplitMath.myShare(1000, listOf(300L, 300L)))
        assertEquals(0L, SplitMath.myShare(1000, listOf(1000L)))
        assertNull(SplitMath.myShare(1000, listOf(600L, 500L)))
        assertNull(SplitMath.myShare(1000, listOf(500L, 0L)))
        assertNull(SplitMath.myShare(1000, emptyList()))
        assertNull(SplitMath.myShare(0, listOf(1L)))
    }

    @Test
    fun balancesKeepTheDirectionOfWhoPaid() {
        val splits = listOf(
            split(1, 1000, 500, mapOf(7L to 500L)),
            split(2, 600, 200, mapOf(7L to 200L, 8L to 200L), payer = 7L),
        )
        // person 7 owes 500, I owe them 200; person 8's share of 7's bill is not my business
        assertEquals(listOf(Balance(7, "KZT", 300)), DebtCalculator.balances(splits, emptyList()))
    }

    @Test
    fun partialAndFullSettlement() {
        val splits = listOf(split(1, 1000, 500, mapOf(7L to 500L)))
        val part = Settlement(1, 7, "KZT", DebtCalculator.settlementAmount(500, 200)!!, time)
        assertEquals(300L, DebtCalculator.balances(splits, listOf(part)).single().amountMinor)
        val rest = Settlement(2, 7, "KZT", DebtCalculator.settlementAmount(300, 999)!!, time)
        assertEquals(300L, rest.amountMinor) // never overshoots
        assertTrue(DebtCalculator.balances(splits, listOf(part, rest)).isEmpty())
        assertEquals(-200L, DebtCalculator.settlementAmount(-500, 200))
        assertNull(DebtCalculator.settlementAmount(0, 100))
    }

    @Test
    fun balancesArePerCurrencyAndConvertedOnlyForTotals() {
        val splits = listOf(
            split(1, 1000, 500, mapOf(7L to 50_000L)),
            split(2, 2000, 1000, mapOf(7L to 1000L), currency = "USD"),
            split(3, 900, 300, mapOf(8L to 1L), payer = 8L, currency = "XXX"),
        )
        val balances = DebtCalculator.balances(splits, emptyList())
        assertEquals(3, balances.size)
        val totals = DebtTotals.of(balances, rates, "KZT")
        assertEquals(500.0 + 10.0 * 500.0, totals.owedToMe, 0.001)
        assertEquals(0.0, totals.iOwe, 0.001)
        assertTrue(totals.approximate)
        assertEquals(setOf("XXX"), totals.unconvertible)
    }

    @Test
    fun spendingCountsOnlyMyShare() {
        val expense = tx(1, TxType.EXPENSE, 9000.0)
        val adj = SpendAdjustments.of(listOf(split(1, 900_000, 300_000, mapOf(7L to 600_000L), txId = 1)), emptyList())
        val result = month(listOf(expense), adj)
        assertEquals(3000.0, result.expenseTotal, 0.001)
        assertEquals(3000.0, result.byCategory.single().second, 0.001)
        assertEquals(3000.0, result.topMerchants.single().second, 0.001)
        assertEquals(3000.0, result.byDay[9].second, 0.001)
        // editing the operation later keeps the others' debts and moves the difference to my share
        assertEquals(4000.0, adj.counted(expense.copy(amount = 10_000.0)), 0.001)
        // an edited currency keeps the proportion
        assertEquals(30.0, adj.counted(expense.copy(amount = 90.0, currency = "USD")), 0.001)
    }

    @Test
    fun splitSomeoneElsePaidDoesNotChangeSpending() {
        val adj = SpendAdjustments.of(
            listOf(split(1, 900_000, 300_000, mapOf(7L to 600_000L), txId = 1, payer = 7L)), emptyList(),
        )
        assertEquals(9000.0, adj.counted(tx(1, TxType.EXPENSE, 9000.0)), 0.0)
    }

    @Test
    fun linkedRepaymentIsNotIncome() {
        val income = listOf(tx(2, TxType.INCOME, 6000.0), tx(3, TxType.INCOME, 1000.0))
        val full = SpendAdjustments.of(emptyList(), listOf(Settlement(1, 7, "KZT", 600_000, time, 2L)))
        assertEquals(1000.0, month(income, full).incomeTotal, 0.001)
        // only the repaid part of a bigger transfer is excluded
        val part = SpendAdjustments.of(emptyList(), listOf(Settlement(1, 7, "KZT", 200_000, time, 2L)))
        assertEquals(5000.0, month(income, part).incomeTotal, 0.001)
        // without a linked transfer income is unchanged
        val none = SpendAdjustments.of(emptyList(), listOf(Settlement(1, 7, "KZT", 200_000, time)))
        assertEquals(7000.0, month(income, none).incomeTotal, 0.001)
    }

    @Test
    fun deletingASplitOrSettlementRestoresTotalsAndBalances() {
        val expense = tx(1, TxType.EXPENSE, 1000.0)
        val splits = listOf(split(1, 100_000, 50_000, mapOf(7L to 50_000L), txId = 1))
        val paid = listOf(Settlement(1, 7, "KZT", 50_000, time))
        assertTrue(DebtCalculator.balances(splits, paid).isEmpty())
        // split deleted after the money came back: it is now mine to return
        assertEquals(-50_000L, DebtCalculator.balances(emptyList(), paid).single().amountMinor)
        assertEquals(1000.0, month(listOf(expense), SpendAdjustments.of(emptyList(), paid)).expenseTotal, 0.001)
        // settlement deleted (undo): the debt is back
        assertEquals(50_000L, DebtCalculator.balances(splits, emptyList()).single().amountMinor)
    }
}

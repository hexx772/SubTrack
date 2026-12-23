package app.subtrack.detection

import app.subtrack.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionResolverTest {
    private val day = 24L * 60 * 60 * 1000
    private val t0 = 1_700_000_000_000L
    private val pkg = "ru.sberbankmobile"

    private fun resolver() = TransactionResolver(BalanceTracker(InMemoryBalanceStore()))

    private fun TransactionResolver.text(
        text: String,
        title: String? = null,
        at: Long = t0,
        pkg: String = this@TransactionResolverTest.pkg,
        expenses: Boolean = true,
        income: Boolean = true,
    ) = resolve(NotificationFields(title = title, text = text), pkg, at, expenses, income)

    private fun Resolution.resolved() = this as Resolution.Resolved
    private fun Resolution.needs() = this as Resolution.NeedsAmount

    // ---------------------------------------------------------------- per-field parsing

    @Test fun merchant_in_title_amount_in_text() {
        val r = resolver().text("Покупка 350 ₽", title = "Пятёрочка").resolved()
        assertEquals(350.0, r.amount, 0.001)
        assertEquals("RUB", r.currency)
        assertEquals("Пятёрочка", r.merchant)
        assertEquals(TxType.EXPENSE, r.type)
        assertEquals(false, r.viaBalance)
    }

    @Test fun bank_name_title_is_not_a_merchant() {
        val r = resolver().text("Покупка 350 ₽", title = "Сбербанк").resolved()
        assertNull(r.merchant)
    }

    @Test fun amount_in_a_text_line_with_empty_text() {
        val fields = NotificationFields(title = "Т-Банк", text = "Новая операция", lines = listOf("Покупка 1 250 ₽ Магнит"))
        val r = resolver().resolve(fields, "com.idamob.tinkoff.android", t0).resolved()
        assertEquals(1250.0, r.amount, 0.001)
        assertEquals("Магнит", r.merchant)
    }

    @Test fun amount_in_latest_messaging_style_message_first() {
        val fields = NotificationFields(
            title = "900",
            messages = listOf("Покупка 100р Лента", "Покупка 200р Магнит"),
        )
        val r = resolver().resolve(fields, "com.google.android.apps.messaging", t0).resolved()
        assertEquals(200.0, r.amount, 0.001) // messages are tried latest first
        assertEquals("Магнит", r.merchant)
    }

    @Test fun operation_in_title_amount_in_text_uses_combined_fallback() {
        val r = resolver().text("350 ₽ Магнит", title = "Оплата").resolved()
        assertEquals(350.0, r.amount, 0.001)
    }

    @Test fun amount_in_bigText_only() {
        val fields = NotificationFields(title = "Банк", text = "Операция по карте", bigText = "Покупка 77 ₽ Кофемания")
        val r = resolver().resolve(fields, pkg, t0).resolved()
        assertEquals(77.0, r.amount, 0.001)
    }

    @Test fun income_is_resolved_per_field() {
        val r = resolver().text("Зачисление зарплаты 85 000р").resolved()
        assertEquals(TxType.INCOME, r.type)
        assertEquals(85000.0, r.amount, 0.001)
    }

    @Test fun track_flags_block_the_type() {
        assertEquals(Resolution.None, resolver().text("Покупка 350р Магнит", expenses = false))
        assertEquals(Resolution.None, resolver().text("Зачисление 500р", income = false))
    }

    @Test fun otp_and_declined_are_ignored() {
        assertEquals(Resolution.None, resolver().text("Код: 123456. Никому не говорите. Покупка 350р"))
        assertEquals(Resolution.None, resolver().text("Отказ: недостаточно средств. Покупка 350р Магнит"))
    }

    // ---------------------------------------------------------------- balance delta

    @Test fun balance_delta_expense_when_amount_missing() {
        val r = resolver()
        r.text("Покупка 350р Пятерочка. Доступно 10 000р", at = t0)
        val second = r.text("Оплата в Магнит. Доступно 9 120р", at = t0 + 60_000).resolved()
        assertEquals(TxType.EXPENSE, second.type)
        assertEquals(880.0, second.amount, 0.001)
        assertEquals("RUB", second.currency)
        assertEquals("Магнит", second.merchant)
        assertTrue(second.viaBalance)
    }

    @Test fun balance_delta_income_direction() {
        val r = resolver()
        r.text("Баланс: 1 000р Покупка 100р Лента", at = t0)
        val inc = r.text("Зачисление. Баланс: 6 000р", at = t0 + 1000).resolved()
        assertEquals(TxType.INCOME, inc.type)
        assertEquals(5000.0, inc.amount, 0.001)
        assertTrue(inc.viaBalance)
    }

    @Test fun balance_delta_respects_track_income_off() {
        val r = resolver()
        r.text("Покупка 100р Лента. Доступно 1 000р", at = t0)
        assertEquals(Resolution.None, r.text("Зачисление. Доступно 6 000р", at = t0 + 1000, income = false))
    }

    @Test fun balance_delta_respects_track_expenses_off() {
        val r = resolver()
        r.text("Покупка 100р Лента. Доступно 1 000р", at = t0, expenses = false)
        assertEquals(Resolution.None, r.text("Оплата в Магнит. Доступно 900р", at = t0 + 1000, expenses = false))
    }

    @Test fun zero_delta_is_ignored() {
        val r = resolver()
        r.text("Покупка 100р Лента. Доступно 1 000р", at = t0)
        assertEquals(Resolution.None, r.text("Оплата в Магнит. Доступно 1 000р", at = t0 + 1000))
    }

    @Test fun two_cards_keep_separate_balances() {
        val r = resolver()
        r.text("MIR-1234 Покупка 10р Лента Доступно 1 000р", at = t0)
        r.text("MIR-5678 Покупка 10р Лента Доступно 50 000р", at = t0 + 1000)
        val a = r.text("MIR-1234 Оплата в Магнит Доступно 900р", at = t0 + 2000).resolved()
        val b = r.text("MIR-5678 Оплата в Магнит Доступно 49 000р", at = t0 + 3000).resolved()
        assertEquals(100.0, a.amount, 0.001)
        assertEquals(1000.0, b.amount, 0.001)
    }

    @Test fun balance_of_another_card_is_not_used() {
        val r = resolver()
        r.text("*1111 Покупка 10р Лента Доступно 1 000р", at = t0)
        // different card mask -> no previous balance for *2222 -> amount stays unknown
        val n = r.text("*2222 Оплата в Магнит Доступно 900р", at = t0 + 1000)
        assertEquals("Магнит", n.needs().merchant)
    }

    @Test fun currency_mismatch_does_not_produce_a_delta() {
        val r = resolver()
        r.text("Покупка 10р Лента. Доступно 1 000р", at = t0)
        val n = r.text("Purchase at Amazon. Available: $20.00", at = t0 + 1000)
        // the previous balance was in RUB: no delta, and it is a purchase with a merchant -> needs an amount
        assertEquals("USD", n.needs().currencyHint)
    }

    @Test fun stale_balance_does_not_produce_a_delta() {
        val r = resolver()
        r.text("Покупка 10р Лента. Доступно 1 000р", at = t0)
        val n = r.text("Оплата в Магнит. Доступно 900р", at = t0 + 31 * day)
        assertEquals("Магнит", n.needs().merchant)
    }

    @Test fun every_notification_with_a_balance_updates_it() {
        val r = resolver()
        r.text("Покупка 10р Лента. Доступно 1 000р", at = t0)
        r.text("Покупка 100р Лента. Доступно 900р", at = t0 + 1000) // has an amount, still moves the balance
        val d = r.text("Оплата в Магнит. Доступно 850р", at = t0 + 2000).resolved()
        assertEquals(50.0, d.amount, 0.001)
    }

    @Test fun balance_delta_direction_must_match_the_operation() {
        val r = resolver()
        r.text("Покупка 10р Лента. Доступно 1 000р", at = t0)
        // a purchase word but the balance went up (other money arrived meanwhile): amount cannot be trusted
        val n = r.text("Оплата в Магнит. Доступно 5 000р", at = t0 + 1000)
        assertEquals("Магнит", n.needs().merchant)
    }

    // ---------------------------------------------------------------- needs amount

    @Test fun purchase_without_amount_needs_amount() {
        val n = resolver().text("Покупка в Перекресток").needs()
        assertEquals("Перекрёсток", n.merchant)
        assertNull(n.currencyHint)
    }

    @Test fun needs_amount_uses_the_cards_last_currency() {
        val r = resolver()
        r.text("Покупка 10р Лента. Доступно 1 000р", at = t0)
        assertEquals("RUB", r.text("Покупка в Перекресток", at = t0 + 1000).needs().currencyHint)
    }

    @Test fun needs_amount_merchant_from_title() {
        val n = resolver().text("Покупка по карте", title = "Вкусвилл").needs()
        assertEquals("ВкусВилл", n.merchant)
    }

    @Test fun purchase_without_merchant_is_not_stored() {
        assertEquals(Resolution.None, resolver().text("Покупка по карте *1234"))
    }

    @Test fun amountless_transfer_or_income_is_not_stored_without_a_delta() {
        assertEquals(Resolution.None, resolver().text("Перевод Ивану И."))
        assertEquals(Resolution.None, resolver().text("Зачисление зарплаты"))
    }

    @Test fun needs_amount_not_created_when_expenses_not_tracked() {
        assertEquals(Resolution.None, resolver().text("Покупка в Перекресток", expenses = false))
    }

    @Test fun ads_and_balance_only_texts_are_ignored() {
        assertEquals(Resolution.None, resolver().text("Акция! Оплата покупок со скидкой в Магнит, подробнее"))
        assertEquals(Resolution.None, resolver().text("Баланс карты: 10 000р"))
    }

    @Test fun empty_notification_is_none() {
        assertEquals(Resolution.None, resolver().resolve(NotificationFields(), pkg, t0))
    }

    // ---------------------------------------------------------------- parser helpers

    @Test fun parse_balance_variants() {
        assertEquals(10000.0, ChargeParser.parseBalance("Доступно 10 000р")!!.value, 0.001)
        assertEquals(8400.0, ChargeParser.parseBalance("Баланс: 8 400р")!!.value, 0.001)
        assertEquals(1234.5, ChargeParser.parseBalance("Available: \$1,234.50")!!.value, 0.001)
        assertEquals("EUR", ChargeParser.parseBalance("Balance 15.20 EUR")!!.currency)
        assertEquals(5000.0, ChargeParser.parseBalance("Остаток по счету: 5000 руб")!!.value, 0.001)
        assertNull(ChargeParser.parseBalance("Покупка 350р"))
    }

    @Test fun card_masks() {
        assertEquals("1234", ChargeParser.extractCardMask("Покупка по *1234"))
        assertEquals("1234", ChargeParser.extractCardMask("карта ••1234 Покупка"))
        assertEquals("1234", ChargeParser.extractCardMask("MIR-1234 15:42 Покупка"))
        assertEquals("4321", ChargeParser.extractCardMask("Visa4321 списание"))
        assertNull(ChargeParser.extractCardMask("Баланс карты 5000р"))
    }

    @Test fun amount_input_parsing() {
        assertEquals(350.0, AmountInput.parse("350")!!, 0.0)
        assertEquals(350.5, AmountInput.parse("350,50")!!, 0.0)
        assertEquals(350.0, AmountInput.parse("350р")!!, 0.0)
        assertEquals(1250.0, AmountInput.parse("1 250 ₽")!!, 0.0)
        assertNull(AmountInput.parse("abc"))
        assertNull(AmountInput.parse("0"))
        assertNull(AmountInput.parse(""))
        assertNull(AmountInput.parse(null))
    }
}

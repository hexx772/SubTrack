package app.subtrack.detection

import app.subtrack.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ParseTransactionTest {

    private fun tx(text: String, title: String? = null): ParsedTransaction =
        requireNotNull(ChargeParser.parseTransaction(text, title)) { "expected a transaction for: $text" }

    private fun none(text: String, title: String? = null) =
        assertNull("expected no transaction for: $text", ChargeParser.parseTransaction(text, title))

    private fun ParsedTransaction.assertIs(type: TxType, amount: Double, currency: String, merchant: String?) {
        assertEquals(type, this.type)
        assertEquals(amount, this.amount, 0.001)
        assertEquals(currency, this.currency)
        assertEquals(merchant, this.merchant)
    }

    // ------------------------------------------------------------ Sber

    @Test fun sber_purchase_with_balance() =
        tx("MIR-1234 15:42 Покупка 1 250р Пятерочка Баланс: 8 400р").assertIs(TxType.EXPENSE, 1250.0, "RUB", "Пятёрочка")

    @Test fun sber_purchase_plain_with_balance_text() =
        tx("Покупка 1 250р Пятерочка Баланс: 8 400р", "СБЕРБАНК").assertIs(TxType.EXPENSE, 1250.0, "RUB", "Пятёрочка")

    @Test fun sber_transfer_out_to_person() =
        tx("Перевод 5000р Ивану И. Баланс: 12 000р").assertIs(TxType.EXPENSE, 5000.0, "RUB", "Перевод Ивану И.")

    @Test fun sber_transfer_in_with_sender_after_amount() =
        tx("Перевод 5000р от Иван Иванович И. Баланс: 17 000р").assertIs(TxType.INCOME, 5000.0, "RUB", "Перевод от Иван Иванович И.")

    @Test fun sber_salary() =
        tx("Зачисление зарплаты 85 000р Баланс: 90 000р").assertIs(TxType.INCOME, 85000.0, "RUB", "Зарплата")

    @Test fun sber_incoming_transfer_phrase() =
        tx("Входящий перевод от Ивана И. 3 000 ₽").assertIs(TxType.INCOME, 3000.0, "RUB", "Перевод от Ивана И.")

    // ------------------------------------------------------------ T-Bank

    @Test fun tbank_purchase_taxi_descriptor() =
        tx("Покупка, карта *1234. 349 RUB. YANDEX*TAXI. Доступно 12 000 RUB").assertIs(TxType.EXPENSE, 349.0, "RUB", "Яндекс Такси")

    @Test fun tbank_topup() =
        tx("Пополнение на 3 000 ₽", "Т-Банк").assertIs(TxType.INCOME, 3000.0, "RUB", "Пополнение")

    @Test fun tbank_cashback() =
        tx("Кэшбэк 120 ₽", "Т-Банк").assertIs(TxType.INCOME, 120.0, "RUB", "Кэшбэк")

    @Test fun tbank_purchase_with_cashback_info_stays_expense() {
        val r = tx("Покупка 500 ₽ Магнит. Кэшбэк 5 ₽. Доступно 9 000 ₽")
        r.assertIs(TxType.EXPENSE, 500.0, "RUB", "Магнит")
    }

    // ------------------------------------------------------------ Alfa / VTB / Ozon / Yandex / Kaspi

    @Test fun alfa_debit_rur_code() =
        tx("Списание 799,00 RUR. Карта *1234. OZON. Остаток 5 000 RUR").assertIs(TxType.EXPENSE, 799.0, "RUB", "Ozon")

    @Test fun alfa_payment_merchant_before_amount() =
        tx("Оплата в OZON на сумму 799 RUR").assertIs(TxType.EXPENSE, 799.0, "RUB", "Ozon")

    @Test fun vtb_card_purchase() =
        tx("Карта *1234: Покупка 1 250,50 руб. Лента. Доступно 5 000 руб.", "ВТБ").assertIs(TxType.EXPENSE, 1250.5, "RUB", "Лента")

    @Test fun ozon_bank_purchase_with_na_prefix() =
        tx("Покупка на 1 250 ₽, Пятерочка. Баланс 2 000 ₽", "Ozon Банк").assertIs(TxType.EXPENSE, 1250.0, "RUB", "Пятёрочка")

    @Test fun yandex_pay_payment_in_store() =
        tx("Оплата 349 ₽ в Яндекс Еда").assertIs(TxType.EXPENSE, 349.0, "RUB", "Яндекс Еда")

    @Test fun kaspi_purchase_tenge() =
        tx("Покупка 3 500 ₸ MAGNUM", "Kaspi Gold").assertIs(TxType.EXPENSE, 3500.0, "KZT", "Magnum")

    @Test fun kaspi_topup_tenge() =
        tx("Пополнение 20 000 ₸", "Kaspi Gold").assertIs(TxType.INCOME, 20000.0, "KZT", "Пополнение")

    @Test fun atm_cash_withdrawal() {
        val r = tx("Снятие наличных 5 000 ₽ ATM 12345. Баланс: 3 000 ₽")
        assertEquals(TxType.EXPENSE, r.type)
        assertEquals(5000.0, r.amount, 0.001)
    }

    @Test fun refund_is_income() {
        val r = tx("Возврат покупки 1 200 ₽ Lamoda")
        assertEquals(TxType.INCOME, r.type)
        assertEquals(1200.0, r.amount, 0.001)
        assertEquals("Lamoda", r.merchant)
    }

    // ------------------------------------------------------------ English

    @Test fun en_spent_at_store() =
        tx("You spent \$12.50 at Starbucks").assertIs(TxType.EXPENSE, 12.5, "USD", "Starbucks")

    @Test fun en_received_from_person() =
        tx("Received \$200 from John").assertIs(TxType.INCOME, 200.0, "USD", "John")

    @Test fun en_card_charged_by() =
        tx("Your card was charged \$9.99 by Netflix").assertIs(TxType.EXPENSE, 9.99, "USD", "Netflix")

    @Test fun en_payment_to() =
        tx("Payment of €45.00 to Lufthansa").assertIs(TxType.EXPENSE, 45.0, "EUR", "Lufthansa")

    @Test fun en_payment_received_is_income() =
        assertEquals(TxType.INCOME, tx("Payment received: \$150.00").type)

    // ------------------------------------------------------------ service matching / merchant cleanup

    @Test fun service_is_matched_from_merchant() {
        val r = tx("Покупка 299 ₽ Netflix. Доступно 1 000 ₽")
        assertEquals("netflix", r.service?.key)
    }

    @Test fun bank_name_in_text_is_not_a_service() {
        val r = tx("СБЕРБАНК. Покупка 349р YANDEX*TAXI Баланс: 12000р")
        assertNull(r.service)
        assertEquals("Яндекс Такси", r.merchant)
    }

    @Test fun descriptor_noise_is_stripped() =
        tx("Покупка 349р PYATEROCHKA 1234 MOSKVA RU Баланс: 5000р").assertIs(TxType.EXPENSE, 349.0, "RUB", "Пятёрочка")

    @Test fun unknown_caps_merchant_is_title_cased() =
        tx("Покупка 349р ГРОМОВ И КО Баланс: 5000р").assertIs(TxType.EXPENSE, 349.0, "RUB", "Громов И Ко")

    @Test fun card_mask_is_not_a_merchant() {
        val r = tx("Списание 100 ₽. Карта *1234. Баланс 900 ₽")
        assertNull(r.merchant)
    }

    @Test fun nbsp_in_amount_is_handled() =
        tx("Покупка 1 250р Магнит").assertIs(TxType.EXPENSE, 1250.0, "RUB", "Магнит")

    @Test fun phone_topup_is_expense() =
        assertEquals(TxType.EXPENSE, tx("Пополнение мобильного 500 ₽ МТС").type)

    // ------------------------------------------------------------ must be ignored

    @Test fun otp_is_ignored() = none("Код подтверждения 123456. Никому не сообщайте. Покупка 1 250р Магнит")
    @Test fun declined_is_ignored() = none("Отказ: Покупка 1 250р Магнит. Недостаточно средств")
    @Test fun declined_en_is_ignored() = none("Your payment of \$20 at Amazon was declined")
    @Test fun balance_only_is_ignored() = none("Баланс карты *1234: 15 320,50 ₽")
    @Test fun ad_is_ignored() = none("Кэшбэк до 10% за покупки в категории «Кафе»! Оформите карту и получите 1 000 ₽")
    @Test fun upcoming_charge_is_ignored() = none("Завтра будет списано 299 ₽ за подписку Netflix")
    @Test fun internal_transfer_is_ignored() = none("Перевод 10 000 ₽ между своими счетами")
    @Test fun to_savings_is_ignored() = none("Перевод 10 000 ₽ на накопительный счёт")
    @Test fun text_without_amount_is_ignored() = none("Покупка совершена")
    @Test fun text_without_operation_is_ignored() = none("Ваш платёж 100 ₽ ожидает подтверждения")
    @Test fun chat_message_without_operation_is_ignored() = none("Привет, скинь 500 ₽ на кофе")
    @Test fun empty_is_ignored() = none("   ")

    // ------------------------------------------------------------ parse() is unchanged for subscriptions

    @Test fun parse_still_works_next_to_parseTransaction() {
        val text = "СБЕРБАНК. Списание 299 ₽ YANDEX*PLUS. Баланс: 10 000 ₽"
        assertNotNull(ChargeParser.parse(text))
        val r = tx(text)
        assertEquals(TxType.EXPENSE, r.type)
        assertEquals("yandex_plus", r.service?.key)
    }

    @Test fun looks_like_transaction_prefilter() {
        assertEquals(true, ChargeParser.looksLikeTransaction("Зачисление зарплаты 85 000р"))
        assertEquals(true, ChargeParser.looksLikeTransaction("Перевод 5000р Ивану И."))
        assertEquals(false, ChargeParser.looksLikeTransaction("Привет! Как дела?"))
    }
}

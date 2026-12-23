package app.subtrack.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargeParserTest {

    private fun parsed(text: String, title: String? = null): ParsedCharge =
        requireNotNull(ChargeParser.parse(text, title)) { "expected a parse result for: $text" }

    private fun ParsedCharge.assertMoney(amount: Double, currency: String) {
        assertEquals(amount, requireNotNull(this.amount), 0.001)
        assertEquals(currency, this.currency)
    }

    // ------------------------------------------------------------ RU banks

    @Test
    fun sber_charge_with_balance_picks_charge_amount() {
        val r = parsed("СБЕРБАНК. Списание 299 ₽ YANDEX*PLUS. Баланс: 10 000 ₽")
        r.assertMoney(299.0, "RUB")
        assertEquals("yandex_plus", r.service?.key)
        assertEquals("Yandex Plus", r.merchant)
        assertTrue(r.isLikelySubscription)
        assertTrue(r.confidence >= 0.8f)
    }

    @Test
    fun tbank_purchase_ignores_available_amount() {
        val r = parsed("Покупка. Карта *4455. 299 ₽. Netflix. Доступно 15 320,50 ₽", title = "Т-Банк")
        r.assertMoney(299.0, "RUB")
        assertEquals("netflix", r.service?.key)
        assertTrue(r.isLikelySubscription)
    }

    @Test
    fun alfa_grouped_amount_with_dot_decimals_and_iso_code() {
        val r = parsed("Alfa-Bank: оплата 1 299.50 RUB, магазин SPOTIFY P1A2B3")
        r.assertMoney(1299.5, "RUB")
        assertEquals("spotify", r.service?.key)
        assertEquals("Spotify", r.merchant)
    }

    @Test
    fun vtb_rub_dot_suffix_and_remaining_balance() {
        val r = parsed("ВТБ: Оплата 449 руб. KINOPOISK.RU, карта *1234. Остаток 5 000 руб.")
        r.assertMoney(449.0, "RUB")
        assertEquals("kinopoisk", r.service?.key)
        assertEquals("Kinopoisk.ru", r.merchant)
    }

    @Test
    fun ozon_bank_premium_subscription() {
        val r = parsed("Списание 199 ₽ — подписка Ozon Premium", title = "Ozon Банк")
        r.assertMoney(199.0, "RUB")
        assertEquals("ozon_premium", r.service?.key)
        assertTrue(r.isLikelySubscription)
    }

    @Test
    fun yandex_pay_comma_decimals() {
        val r = parsed("Яндекс Пэй: оплата 399,00 ₽ Яндекс Плюс")
        r.assertMoney(399.0, "RUB")
        assertEquals("yandex_plus", r.service?.key)
    }

    @Test
    fun title_is_used_for_service_matching() {
        val r = parsed("Списание 399 ₽", title = "Netflix")
        r.assertMoney(399.0, "RUB")
        assertEquals("netflix", r.service?.key)
        assertTrue(r.isLikelySubscription)
    }

    @Test
    fun autopay_wording_marks_unknown_merchant_as_subscription() {
        val r = parsed("Автоплатёж по подписке 450 ₽ Мегафон ТВ")
        r.assertMoney(450.0, "RUB")
        assertTrue(r.isLikelySubscription)
    }

    // ------------------------------------------------------------ KZ and other currencies

    @Test
    fun kaspi_tenge_symbol_with_available_balance() {
        val r = parsed("Покупка: 2 990 ₸. Spotify. Доступно: 150 000 ₸")
        r.assertMoney(2990.0, "KZT")
        assertEquals("spotify", r.service?.key)
    }

    @Test
    fun tenge_word_suffix() {
        val r = parsed("Оплата 12 000 тг Okko")
        r.assertMoney(12000.0, "KZT")
        assertEquals("okko", r.service?.key)
    }

    @Test
    fun iso_code_prefix_with_grouping() {
        val r = parsed("Оплата KZT 2 990 Spotify")
        r.assertMoney(2990.0, "KZT")
    }

    @Test
    fun byn_br_prefix() {
        val r = parsed("Оплата Br 15,90 SPOTIFY")
        r.assertMoney(15.9, "BYN")
        assertEquals("spotify", r.service?.key)
    }

    @Test
    fun uah_symbol_prefix() {
        val r = parsed("Оплата ₴99 Netflix")
        r.assertMoney(99.0, "UAH")
    }

    @Test
    fun pound_symbol_integer() {
        val r = parsed("You paid £5 to Twitch")
        r.assertMoney(5.0, "GBP")
        assertEquals("twitch", r.service?.key)
    }

    @Test
    fun rupee_symbol_prefix() {
        val r = parsed("Payment ₹499 to Netflix")
        r.assertMoney(499.0, "INR")
    }

    @Test
    fun lira_symbol_with_comma_decimals() {
        val r = parsed("Charged ₺59,99 by Spotify")
        r.assertMoney(59.99, "TRY")
    }

    @Test
    fun yen_symbol_with_thousands_comma() {
        val r = parsed("Charged ¥1,200 by Crunchyroll")
        r.assertMoney(1200.0, "JPY")
        assertEquals("crunchyroll", r.service?.key)
    }

    @Test
    fun ruble_symbol_prefix() {
        val r = parsed("Оплата ₽299 Okko")
        r.assertMoney(299.0, "RUB")
    }

    @Test
    fun rub_word_with_comma_decimals() {
        val r = parsed("Списание 299,00 руб. Kinopoisk")
        r.assertMoney(299.0, "RUB")
    }

    @Test
    fun non_breaking_and_thin_spaces_in_grouping() {
        parsed("Списание 1 299 ₽ Okko").assertMoney(1299.0, "RUB")
        parsed("Списание 1 299,50 ₽ Okko").assertMoney(1299.5, "RUB")
    }

    // ------------------------------------------------------------ EN / receipts

    @Test
    fun english_you_paid_to_merchant() {
        val r = parsed("Chase: You paid \$9.99 to Spotify.")
        r.assertMoney(9.99, "USD")
        assertEquals("spotify", r.service?.key)
        assertEquals("Spotify", r.merchant)
    }

    @Test
    fun usd_code_prefix_and_dotted_merchant() {
        val r = parsed("Purchase USD 9.99 NETFLIX.COM")
        r.assertMoney(9.99, "USD")
        assertEquals("netflix", r.service?.key)
        assertEquals("Netflix.com", r.merchant)
    }

    @Test
    fun dollar_suffix_with_comma_decimals() {
        val r = parsed("Покупка 9,99 \$ NETFLIX.COM")
        r.assertMoney(9.99, "USD")
        assertEquals("netflix", r.service?.key)
    }

    @Test
    fun euro_symbol_prefix_and_eur_suffix() {
        parsed("Your payment of €4,99 to Deezer").assertMoney(4.99, "EUR")
        parsed("Charged 4.99 EUR by Deezer").assertMoney(4.99, "EUR")
    }

    @Test
    fun google_play_russian_renewal_without_amount() {
        val r = parsed("Ваша подписка на YouTube Premium продлена", title = "Google Play")
        assertNull(r.amount)
        assertEquals("youtube_premium", r.service?.key)
        assertTrue(r.isLikelySubscription)
        assertEquals("YouTube Premium", r.merchant)
    }

    @Test
    fun google_play_english_renewal_with_amount() {
        val r = parsed("Your Netflix subscription was renewed. You were charged \$15.49.", title = "Google Play")
        r.assertMoney(15.49, "USD")
        assertEquals("netflix", r.service?.key)
        assertTrue(r.isLikelySubscription)
    }

    @Test
    fun google_star_aggregator_is_a_subscription() {
        val r = parsed("Card purchase \$13.99 at GOOGLE *YouTube Premium")
        r.assertMoney(13.99, "USD")
        assertEquals("youtube_premium", r.service?.key)
        assertEquals("YouTube Premium", r.merchant)
        assertTrue(r.isLikelySubscription)
    }

    @Test
    fun apple_bill_aggregator_is_a_subscription() {
        val r = parsed("Покупка 199 ₽ APPLE.COM/BILL")
        r.assertMoney(199.0, "RUB")
        assertTrue(r.isLikelySubscription)
        assertTrue(r.merchant.orEmpty().startsWith("Apple", ignoreCase = true))
    }

    @Test
    fun cashback_line_does_not_replace_charge_amount() {
        val r = parsed("Покупка 299 ₽ Netflix. Кэшбэк 3 ₽")
        r.assertMoney(299.0, "RUB")
    }

    // ------------------------------------------------------------ non-subscription and gating

    @Test
    fun ordinary_purchase_is_parsed_but_not_a_subscription() {
        val r = parsed("Покупка 150 ₽ Пятерочка")
        r.assertMoney(150.0, "RUB")
        assertFalse(r.isLikelySubscription)
        assertNull(r.service)
        assertTrue(r.confidence < 0.7f)
    }

    @Test
    fun ambiguous_store_brand_alone_is_not_a_subscription() {
        val r = parsed("Оплата 1 500 ₽ Wildberries")
        assertNull(r.service)
        assertFalse(r.isLikelySubscription)
    }

    @Test
    fun ambiguous_brand_with_premium_marker_is_a_subscription() {
        val r = parsed("Списание 299 ₽ Telegram Premium")
        assertEquals("telegram_premium", r.service?.key)
        assertTrue(r.isLikelySubscription)
    }

    // ------------------------------------------------------------ negatives

    @Test
    fun refund_returns_null() {
        assertNull(ChargeParser.parse("Возврат 299 ₽ Netflix"))
        assertNull(ChargeParser.parse("Refund of \$9.99 from Netflix"))
    }

    @Test
    fun incoming_money_returns_null() {
        assertNull(ChargeParser.parse("Перевод от Ивана И. 1 500 ₽"))
        assertNull(ChargeParser.parse("Зачисление 5 000 ₽ на карту *1234"))
        assertNull(ChargeParser.parse("Пополнение счета 3 000 ₽"))
    }

    @Test
    fun otp_codes_return_null() {
        assertNull(ChargeParser.parse("Код подтверждения 482913. Никому не сообщайте."))
        assertNull(ChargeParser.parse("Пароль: 4821. Оплата 299 ₽ Netflix"))
        assertNull(ChargeParser.parse("Your verification code is 123456"))
    }

    @Test
    fun balance_only_message_returns_null() {
        assertNull(ChargeParser.parse("Ваш баланс: 10 000 ₽"))
        assertNull(ChargeParser.parse("Баланс карты *1234: 25 000 ₽. Доступно: 24 000 ₽"))
    }

    @Test
    fun cashback_only_returns_null() {
        assertNull(ChargeParser.parse("Начислен кэшбэк 15 ₽"))
    }

    @Test
    fun declined_payment_returns_null() {
        assertNull(ChargeParser.parse("Платеж отклонен: недостаточно средств"))
    }

    @Test
    fun unrelated_text_returns_null() {
        assertNull(ChargeParser.parse("Привет, как дела?"))
        assertNull(ChargeParser.parse("   "))
    }

    // ------------------------------------------------------------ lenient mode (shared text)

    @Test
    fun lenient_mode_accepts_bare_amount_but_strict_does_not() {
        assertNull(ChargeParser.parse("Total 15 USD"))
        val r = ChargeParser.parse("Total 15 USD", lenient = true)
        assertNotNull(r)
        assertEquals(15.0, requireNotNull(r?.amount), 0.001)
        assertEquals("USD", r?.currency)
    }

    @Test
    fun lenient_mode_still_rejects_refunds() {
        assertNull(ChargeParser.parse("Refund 15 USD", lenient = true))
    }

    @Test
    fun helper_predicates() {
        assertTrue(ChargeParser.looksLikeCharge("Списание 100 ₽"))
        assertFalse(ChargeParser.looksLikeCharge("Привет"))
        assertTrue(ChargeParser.hasSubscriptionWords("Your subscription renews"))
        assertFalse(ChargeParser.hasSubscriptionWords("Покупка в магазине"))
    }

    // ------------------------------------------------------------ glued currency suffix

    @Test
    fun glued_ruble_suffix_prefers_charge_over_balance() {
        val r = parsed("Оплата 299р KINOPOISK Баланс: 15 000р", "СберБанк")
        r.assertMoney(299.0, "RUB")
        assertEquals("kinopoisk", r.service?.key)
    }

    @Test
    fun glued_suffix_variants() {
        parsed("Оплата 299р. Netflix").assertMoney(299.0, "RUB")
        parsed("Оплата 299руб Netflix").assertMoney(299.0, "RUB")
        parsed("Оплата 299руб. Netflix").assertMoney(299.0, "RUB")
        parsed("Оплата 1 299,50р Netflix").assertMoney(1299.5, "RUB")
        parsed("Оплата 15$ Netflix").assertMoney(15.0, "USD")
        parsed("Оплата 9.99€ Netflix").assertMoney(9.99, "EUR")
        parsed("Оплата 500тг Netflix").assertMoney(500.0, "KZT")
    }

    @Test
    fun letter_r_inside_words_is_not_a_currency() {
        val r = ChargeParser.parse("Оплата заказа 2 раза в Netflix")
        assertNull(r?.amount)
    }

    // ------------------------------------------------------------ brand overlaps

    @Test
    fun mts_premium_is_not_kion() {
        val r = parsed("Списание 349 ₽ MTS PREMIUM подписка. Баланс: 5 000 ₽", "900")
        assertEquals("mts_premium", r.service?.key)
        r.assertMoney(349.0, "RUB")
        assertEquals("mts_premium", parsed("Списание 349 ₽ МТС Премиум подписка", "900").service?.key)
        assertEquals("kion", parsed("Списание 299 ₽ KION подписка", "900").service?.key)
        assertEquals("kion", parsed("Списание 299 ₽ КИОН подписка", "900").service?.key)
    }

    @Test
    fun yandex_plus_vs_music_vs_kinopoisk() {
        assertEquals("yandex_plus", parsed("Списание 399 ₽ Яндекс Плюс подписка").service?.key)
        assertEquals("yandex_music", parsed("Списание 299 ₽ Яндекс Музыка подписка").service?.key)
        assertEquals("kinopoisk", parsed("Списание 299 ₽ Кинопоиск подписка").service?.key)
    }

    @Test
    fun sber_prime_vs_sber_and_zvuk() {
        assertEquals("sber_prime", parsed("Списание 299 ₽ СберПрайм", "СберБанк").service?.key)
        assertEquals("zvuk", parsed("Списание 249 ₽ СберЗвук подписка", "СберБанк").service?.key)
    }

    @Test
    fun vk_combo_vs_vk_music() {
        assertEquals("vk_combo", parsed("Списание 249 ₽ VK Combo подписка").service?.key)
        assertEquals("vk_music", parsed("Списание 269 ₽ VK Музыка подписка").service?.key)
    }

    @Test
    fun ozon_premium_vs_ozon() {
        assertEquals("ozon_premium", parsed("Списание 199 ₽ Ozon Premium подписка").service?.key)
        assertNull(ChargeParser.parse("Оплата 1 500 ₽ OZON заказ 123", "Т-Банк")?.service)
    }
}

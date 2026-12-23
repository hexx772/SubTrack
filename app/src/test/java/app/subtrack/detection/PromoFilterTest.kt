package app.subtrack.detection

import app.subtrack.domain.model.AmountRule
import app.subtrack.domain.model.AmountSource
import app.subtrack.domain.model.RuleKind
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v4: ads / promos / service messages must not become transactions; real operations of KZ + RU banks must. */
class PromoFilterTest {
    private val t0 = 1_700_000_000_000L
    private val kaspi = "kz.kaspi.mobile"

    private fun resolve(text: String, title: String? = null, pkg: String = kaspi): Resolution =
        TransactionResolver(BalanceTracker(InMemoryBalanceStore())).resolve(NotificationFields(title = title, text = text), pkg, t0)

    private fun assertRejected(text: String, title: String? = null) {
        assertEquals("must be rejected: $text", Resolution.None, resolve(text, title))
        assertNull("parseTransaction must reject: $text", ChargeParser.parseTransaction(text, title))
    }

    private fun assertOperation(text: String, type: TxType, amount: Double, currency: String, title: String? = null, pkg: String = kaspi) {
        val r = resolve(text, title, pkg)
        assertTrue("must be recorded: $text but was $r", r is Resolution.Resolved)
        r as Resolution.Resolved
        assertEquals(type, r.type)
        assertEquals(amount, r.amount, 0.001)
        assertEquals(currency, r.currency)
    }

    // ---------------------------------------------------------------- advertising / informational (must be rejected)

    @Test fun ad_cashback_up_to_percent() = assertRejected("Кэшбэк до 30% в Magnum")
    @Test fun ad_credit_approved() = assertRejected("Вам одобрен кредит до 2 000 000 ₸")
    @Test fun ad_dollar_rate() = assertRejected("Курс доллара 470 ₸")
    @Test fun ad_dont_miss_discounts() = assertRejected("Не пропустите: скидки до 50%")
    @Test fun upcoming_subscription_charge() = assertRejected("Завтра спишется 2 990 ₸ за подписку")
    @Test fun ad_update_app() = assertRejected("Обновите приложение")
    @Test fun ad_get_gift_for_card() = assertRejected("Получите 5 000 ₸ в подарок за оформление карты")
    @Test fun ad_topup_with_bonus() = assertRejected("Пополнение от 10 000 ₸ — бонус 5%")
    @Test fun kaspi_red_installment_ad() = assertRejected("Kaspi Red: рассрочка 0-0-12 в Technodom. Подробнее kaspi.kz/shop")
    @Test fun halyk_deposit_ad() = assertRejected("Halyk Bank: депозит под 18% годовых. Оформите онлайн!", "Halyk")
    @Test fun ad_with_https_link() = assertRejected("Оплата ЖКХ без комиссии! Переходите https://halykbank.kz/pay")
    @Test fun ad_invite_friend_gift() = assertRejected("Перевод 500 ₸ в подарок за приглашение друга")
    @Test fun ad_preapproved_credit() = assertRejected("Предодобрен кредит 1 500 000 ₸. Узнайте условия")
    @Test fun ad_only_until_sunday() = assertRejected("Только до воскресенья: скидка 20% на покупки от 10 000 ₸")
    @Test fun ad_lottery() = assertRejected("Розыгрыш 1 000 000 ₸ среди клиентов! Участвуйте")
    @Test fun ad_win() = assertRejected("Выиграйте 100 000 ₸")
    @Test fun declined_purchase() = assertRejected("Покупка 3 500 ₸ отклонена. Недостаточно средств")
    @Test fun payment_not_passed() = assertRejected("Оплата 3 500 ₸ не прошла")
    @Test fun reminder_upcoming_withdrawal() = assertRejected("Напоминаем: 5 мая списание 1 990 ₽ за подписку")
    @Test fun upcoming_credit_payment() = assertRejected("Предстоящий платёж 12 000 ₸ по кредиту")
    @Test fun new_exchange_rate() = assertRejected("Новый курс: 1 USD = 90 ₽, покупка 89 ₽")
    @Test fun currency_rates_message() = assertRejected("Курс валют: USD 470.5 ₸")
    @Test fun otp_inside_payment() = assertRejected("Код подтверждения 123456. Оплата 5 000 ₸ в MAGNUM")
    @Test fun login_alert() = assertRejected("Новый вход в Kaspi.kz с устройства Samsung. Если это не вы, позвоните 8 800")
    @Test fun savings_rate_ad() = assertRejected("Сбер: ставка по вкладу до 16% годовых. Пополнение от 50 000 ₽")
    @Test fun installment_from_amount() = assertRejected("Оплатите покупку в рассрочку от 3 000 ₸ в месяц")
    @Test fun cashback_promo_bound_amount() = assertRejected("Только сегодня: кэшбэк 10% при оплате картой в Магнит, до 5 000 ₽")
    @Test fun ad_order_card() = assertRejected("Закажите карту и получите 500 ₽", "Т-Банк")
    @Test fun ad_bonus_first_purchase() = assertRejected("Бонус 500 ₽ за первую покупку")
    @Test fun ad_english_cashback() = assertRejected("Get up to 10% cashback on purchases! Limited time offer!")
    @Test fun upcoming_english_charge() = assertRejected("Your payment of \$5 will be charged tomorrow")
    @Test fun ad_kazakh_discount() = assertRejected("Жеңілдік 20%! Kaspi Gold картасымен төлеңіз")
    @Test fun failed_kazakh() = assertRejected("Төлем 3 500 ₸ қабылданбады")
    @Test fun ad_topup_with_action() = assertRejected("Пополнение счёта на 5 000 ₸ с бонусом 10% — акция!")
    @Test fun ad_commission_free_transfer() = assertRejected("Перевод 10 000 ₸ на карту без комиссии! Попробуйте")
    @Test fun ad_question_marketing() = assertRejected("Хотите кэшбэк 5 000 ₸ за покупку?")
    @Test fun ad_amount_from_bound() = assertRejected("Оплата в рассрочку: платёж от 2 000 ₸")
    @Test fun ad_subscribe_channel() = assertRejected("Подписывайтесь на наш канал и получайте подарки! Оплата 0 ₸")
    @Test fun ad_credit_limit_promo() = assertRejected("Ваш кредитный лимит увеличен до 500 000 ₸")
    @Test fun ad_promo_sale() = assertRejected("Распродажа в Technodom: покупка в рассрочку 12 000 ₸ в месяц")

    // ---------------------------------------------------------------- real operations (must still be recorded)

    @Test fun kaspi_purchase() = assertOperation("Покупка 3 500 ₸, MAGNUM", TxType.EXPENSE, 3500.0, "KZT")
    @Test fun kaspi_transfer_in() = assertOperation("Перевод 10 000 ₸ от Айгерим К.", TxType.INCOME, 10000.0, "KZT")
    @Test fun kaspi_topup() = assertOperation("Пополнение 50 000 ₸", TxType.INCOME, 50000.0, "KZT")
    @Test fun kaspi_purchase_with_card_and_available() =
        assertOperation("Покупка 12 450 ₸. Kaspi Gold *1234. Доступно 87 000 ₸", TxType.EXPENSE, 12450.0, "KZT")
    @Test fun kaspi_kazakh_purchase() = assertOperation("Сатып алу 3 500 ₸, MAGNUM", TxType.EXPENSE, 3500.0, "KZT")
    @Test fun kaspi_kazakh_transfer() = assertOperation("Аударым 10 000 ₸ Айгерим К.", TxType.EXPENSE, 10000.0, "KZT")
    @Test fun halyk_payment() =
        assertOperation("Оплата 2 500 ₸ Glovo. Карта *4567. Остаток 14 320 ₸", TxType.EXPENSE, 2500.0, "KZT", pkg = "kz.halykbank.onlinebank")
    @Test fun halyk_kazakh_balance_word() =
        assertOperation("Сатып алу 2 500 ₸ Glovo. Қалдық 14 320 ₸", TxType.EXPENSE, 2500.0, "KZT", pkg = "kz.halykbank.onlinebank")
    @Test fun halyk_write_off() =
        assertOperation("Списание 25 000 ₸ с карты *4567. Баланс 120 000 ₸", TxType.EXPENSE, 25000.0, "KZT", pkg = "kz.halykbank.onlinebank")
    @Test fun freedom_purchase() =
        assertOperation("Покупка. Freedom Bank *8888. 4 200 ₸ ASTYK. Доступно 56 000 ₸", TxType.EXPENSE, 4200.0, "KZT", pkg = "kz.freedom.finance")
    @Test fun jusan_atm_withdrawal() =
        assertOperation("Снятие наличных 20 000 ₸ в банкомате. Карта *4567", TxType.EXPENSE, 20000.0, "KZT", pkg = "kz.jusan.mobile")
    @Test fun sber_purchase_sms() =
        assertOperation("MIR-1234 12:30 Покупка 350р MAGNIT Баланс: 9 120р", TxType.EXPENSE, 350.0, "RUB", pkg = "ru.sberbankmobile")
    @Test fun sber_transfer_in() =
        assertOperation("СЧЁТ1234 12:30 Перевод 5000р от Иван И. Баланс 12 000р", TxType.INCOME, 5000.0, "RUB", pkg = "ru.sberbankmobile")
    @Test fun tbank_purchase() =
        assertOperation("Покупка, карта *1234. 1 250 ₽. Пятёрочка. Доступно 8 750 ₽", TxType.EXPENSE, 1250.0, "RUB", pkg = "com.idamob.tinkoff.android")
    @Test fun alfa_payment() =
        assertOperation("Оплата 799 RUR OZON.RU, карта *5678. Остаток 10 000 RUR", TxType.EXPENSE, 799.0, "RUB", pkg = "ru.alfabank.mobile.android")
    @Test fun vtb_purchase() =
        assertOperation("Карта *4321: покупка 1 000 ₽ Лента. Баланс 5 000 ₽", TxType.EXPENSE, 1000.0, "RUB", pkg = "ru.vtb24.mobilebanking.android")
    @Test fun sms_purchase_via_messaging_app() =
        assertOperation("ECMC1234 12:30 Покупка 700р VKUSVILL Баланс 3 000р", TxType.EXPENSE, 700.0, "RUB", pkg = "com.google.android.apps.messaging")
    @Test fun salary_credited() =
        assertOperation("Зачисление 45 000 ₽ Зарплата. Карта *1111. Баланс 50 000 ₽", TxType.INCOME, 45000.0, "RUB", pkg = "ru.alfabank.mobile.android")
    @Test fun english_purchase() =
        assertOperation("Purchase of \$12.50 at AMAZON. Card *9999", TxType.EXPENSE, 12.5, "USD", pkg = "com.revolut.revolut")
    @Test fun english_you_paid() =
        assertOperation("You paid 5.99 USD to SPOTIFY. Balance 100 USD", TxType.EXPENSE, 5.99, "USD", pkg = "com.revolut.revolut")
    @Test fun merchant_title_amount_body() =
        assertOperation("Покупка 350 ₽", TxType.EXPENSE, 350.0, "RUB", title = "Пятёрочка", pkg = "ru.sberbankmobile")
    @Test fun money_in_cashback_real() =
        assertOperation("Кэшбэк 120 ₽ зачислен на карту *1234", TxType.INCOME, 120.0, "RUB", pkg = "com.idamob.tinkoff.android")

    @Test fun amountless_purchase_still_asks() {
        val r = resolve("Покупка в Магнум")
        assertTrue(r is Resolution.NeedsAmount)
        assertEquals("Magnum", (r as Resolution.NeedsAmount).merchant)
    }

    @Test fun amountless_promo_is_rejected() = assertEquals(Resolution.None, resolve("Покупка в рассрочку 0% в Магнум — акция"))

    // ---------------------------------------------------------------- notification metadata

    @Test fun promo_channel_ids() {
        for (id in listOf("promo", "marketing_channel", "advert", "news", "special_offers", "акции", "реклама", "новости")) {
            assertTrue(id, NotificationMeta.isPromoChannel(id))
        }
    }

    @Test fun payment_channel_ids_are_not_promo() {
        for (id in listOf("transactions", "payments", "default", "operations", "sms", null, "")) {
            assertFalse(id.toString(), NotificationMeta.isPromoChannel(id))
        }
    }

    @Test fun promo_categories() {
        assertTrue(NotificationMeta.isPromoCategory("promo"))
        assertTrue(NotificationMeta.isPromoCategory("recmnd"))
        assertTrue(NotificationMeta.isPromoCategory("social"))
        assertFalse(NotificationMeta.isPromoCategory("msg"))
        assertFalse(NotificationMeta.isPromoCategory(null))
        assertTrue(NotificationMeta.isPromotional("default", "promo"))
        assertFalse(NotificationMeta.isPromotional("payments", "msg"))
    }

    // ---------------------------------------------------------------- shape hash + rule matching

    @Test fun shape_replaces_digits_amounts_masks_and_times() {
        val s = NotificationShape.shape("Покупка 3 500 ₸, MAGNUM. Kaspi Gold *1234. 12:30 Доступно 87 000.50 ₸")
        assertFalse(s.any { it.isDigit() })
        assertTrue(s.contains("magnum"))
    }

    @Test fun shape_hash_is_stable_across_amounts() {
        assertEquals(
            NotificationShape.hash("Покупка 3 500 ₸, MAGNUM *1234"),
            NotificationShape.hash("покупка 120 ₸, magnum  *9876"),
        )
    }

    @Test fun shape_hash_differs_for_other_text() {
        assertNotEquals(NotificationShape.hash("Покупка 3 500 ₸, MAGNUM"), NotificationShape.hash("Покупка 3 500 ₸, SMALL"))
    }

    @Test fun shape_hash_does_not_contain_text() {
        val h = NotificationShape.hash("Покупка 3 500 ₸, MAGNUM")!!
        assertEquals(32, h.length)
        assertTrue(h.all { it in "0123456789abcdef" })
        assertNull(NotificationShape.hash("   "))
    }

    private fun amountRule(pkg: String, key: String, amount: Double = 1200.0, created: Long = 1, id: Long = 1) = AmountRule(
        id = id, kind = RuleKind.AMOUNT, merchantKey = key, sourcePackage = pkg, label = key, amount = amount,
        currency = "KZT", category = SpendCategory.GROCERIES, createdAt = created,
    )

    @Test fun rule_matches_same_package_and_merchant() {
        val rules = listOf(amountRule(kaspi, "magnum"))
        assertNotNull(AmountRuleMatcher.findAmount(rules, kaspi, "magnum"))
    }

    @Test fun rule_falls_back_to_any_package() {
        val rules = listOf(amountRule("kz.halykbank.onlinebank", "magnum"))
        assertNotNull(AmountRuleMatcher.findAmount(rules, kaspi, "magnum"))
    }

    @Test fun rule_prefers_same_package_over_newer_other_package() {
        val rules = listOf(amountRule(kaspi, "magnum", 100.0, 1, 1), amountRule("kz.halykbank.onlinebank", "magnum", 999.0, 5, 2))
        assertEquals(100.0, AmountRuleMatcher.findAmount(rules, kaspi, "magnum")!!.amount!!, 0.0)
    }

    @Test fun rule_does_not_match_other_merchant_or_ignore_kind() {
        val ignore = amountRule(kaspi, "magnum").copy(kind = RuleKind.IGNORE)
        assertNull(AmountRuleMatcher.findAmount(listOf(amountRule(kaspi, "silpo")), kaspi, "magnum"))
        assertNull(AmountRuleMatcher.findAmount(listOf(ignore), kaspi, "magnum"))
        assertNull(AmountRuleMatcher.findAmount(listOf(amountRule(kaspi, "magnum")), kaspi, ""))
    }

    @Test fun ignore_rule_matches_package_channel_and_shape() {
        val rule = AmountRule(kind = RuleKind.IGNORE, merchantKey = "x", sourcePackage = kaspi, channelId = "ch", shapeHash = "abc", label = "X")
        assertTrue(AmountRuleMatcher.isIgnored(listOf(rule), kaspi, "ch", "abc"))
        assertFalse(AmountRuleMatcher.isIgnored(listOf(rule), kaspi, "other", "abc"))
        assertFalse(AmountRuleMatcher.isIgnored(listOf(rule), "kz.halykbank.onlinebank", "ch", "abc"))
        assertFalse(AmountRuleMatcher.isIgnored(listOf(rule), kaspi, "ch", "zzz"))
        assertFalse(AmountRuleMatcher.isIgnored(listOf(rule), kaspi, "ch", null))
        assertTrue(AmountRuleMatcher.isIgnored(listOf(rule.copy(channelId = null)), kaspi, "any", "abc"))
    }

    // ---------------------------------------------------------------- resolver integration with AMOUNT rules

    private fun resolverWith(rules: List<AmountRule>, text: String, pkg: String = kaspi): Resolution =
        TransactionResolver(BalanceTracker(InMemoryBalanceStore()))
            .resolve(NotificationFields(text = text), pkg, t0, rules = rules)

    @Test fun amountless_purchase_uses_remembered_amount() {
        val rule = amountRule(kaspi, "magnum")
        val r = resolverWith(listOf(rule), "Покупка в Магнум")
        assertTrue(r is Resolution.Resolved)
        r as Resolution.Resolved
        assertEquals(1200.0, r.amount, 0.0)
        assertEquals("KZT", r.currency)
        assertEquals(AmountSource.RULE, r.amountSource)
        assertEquals(rule, r.rule)
    }

    @Test fun amountless_purchase_without_rule_still_needs_amount() {
        assertTrue(resolverWith(emptyList(), "Покупка в Магнум") is Resolution.NeedsAmount)
        assertTrue(resolverWith(listOf(amountRule(kaspi, "silpo")), "Покупка в Магнум") is Resolution.NeedsAmount)
    }

    @Test fun rule_from_other_package_is_used_as_fallback() {
        val r = resolverWith(listOf(amountRule("kz.halykbank.onlinebank", "magnum")), "Покупка в Магнум")
        assertTrue(r is Resolution.Resolved)
    }

    @Test fun parsed_amount_wins_over_rule() {
        val r = resolverWith(listOf(amountRule(kaspi, "magnum")), "Покупка 3 500 ₸, Магнум") as Resolution.Resolved
        assertEquals(3500.0, r.amount, 0.0)
        assertEquals(AmountSource.PARSED, r.amountSource)
        assertNull(r.rule)
    }

    @Test fun balance_delta_wins_over_rule() {
        val tracker = BalanceTracker(InMemoryBalanceStore())
        val resolver = TransactionResolver(tracker)
        resolver.resolve(NotificationFields(text = "Баланс: 10 000 ₸"), kaspi, t0)
        val r = resolver.resolve(
            NotificationFields(text = "Покупка в Магнум. Доступно 8 000 ₸"), kaspi, t0 + 60_000, rules = listOf(amountRule(kaspi, "magnum")),
        ) as Resolution.Resolved
        assertEquals(2000.0, r.amount, 0.001)
        assertEquals(AmountSource.BALANCE, r.amountSource)
    }

    @Test fun rule_is_not_applied_when_expenses_are_not_tracked() {
        val r = TransactionResolver(BalanceTracker(InMemoryBalanceStore()))
            .resolve(NotificationFields(text = "Покупка в Магнум"), kaspi, t0, trackExpenses = false, rules = listOf(amountRule(kaspi, "magnum")))
        assertEquals(Resolution.None, r)
    }

    @Test fun rule_without_currency_uses_hint_or_asks() {
        val noCurrency = amountRule(kaspi, "magnum").copy(currency = null)
        assertTrue(resolverWith(listOf(noCurrency), "Покупка в Магнум") is Resolution.NeedsAmount)
        val r = resolverWith(listOf(noCurrency), "Покупка в Магнум. Доступно 9 120 ₸") // currency hint from the balance
        assertTrue(r is Resolution.Resolved)
        assertEquals("KZT", (r as Resolution.Resolved).currency)
    }
}

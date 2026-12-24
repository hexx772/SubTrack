package app.subtrack.detection

import app.subtrack.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every message here is synthetic: written to be plausible, not copied from a bank. */
class AnyBankParsingTest {

    private fun resolve(title: String?, text: String, bare: Boolean = true, source: String = "kz.tsb.app24") =
        TransactionResolver(BalanceTracker(InMemoryBalanceStore())).resolve(
            NotificationFields(title, text), source, 1_700_000_000_000L, bare = bare,
        )

    private fun check(
        title: String?,
        text: String,
        type: TxType,
        amount: Double,
        currency: String = "KZT",
        merchant: String? = null,
        bare: Boolean = true,
    ) {
        val r = resolve(title, text, bare) as? Resolution.Resolved ?: throw AssertionError("not recorded: $title | $text")
        assertEquals(text, type, r.type)
        assertEquals(text, amount, r.amount, 0.001)
        assertEquals(text, currency, r.currency)
        if (merchant != null) assertTrue("$text -> ${r.merchant}", merchant.equals(r.merchant, ignoreCase = true))
    }

    private fun none(title: String?, text: String, bare: Boolean = true) =
        assertEquals("recorded: $title | $text", Resolution.None, resolve(title, text, bare))

    // ---- the two formats seen on a real phone (values replaced)

    @Test fun wallet_amount_with_card_under_a_merchant_title() {
        for (sep in listOf(" ", "\u00a0", "\u202f")) {
            check(
                "TEST MINIMARKET", "1${sep}050,00\u00a0₸ с карты PayCard ••1234",
                TxType.EXPENSE, 1050.0, merchant = "TEST MINIMARKET",
            )
        }
    }

    /** What 1.0.1 did: every path required an operation word, so this was silently dropped. */
    @Test fun wallet_format_is_not_recorded_without_the_bare_form() =
        none("TEST MINIMARKET", "1 050,00 ₸ с карты PayCard ••1234", bare = false)

    @Test fun bank_purchase_with_glued_symbol_and_cut_off_tail() {
        val tails = listOf(
            "…", " Баланс: 12 000₸", " Доступно 12 000,50 ₸.", " Карта *1234.", " 25.12.2026 15:42", " Карта ••1234. Остаток: 900₸",
        )
        for (tail in tails) {
            for (amount in listOf("1 050₸", "1\u00a0050₸", "1\u202f050 ₸")) {
                check(
                    "Списание с карты", "Вы оплатили $amount в TEST MINIMARKET.$tail",
                    TxType.EXPENSE, 1050.0, merchant = "TEST MINIMARKET",
                )
            }
        }
    }

    // ---- synthetic Alatau / Jusan style, RU and KZ

    @Test fun alatau_style_messages() {
        check("Alatau City Bank", "Покупка 2 300 ₸ MAGNUM. Доступно 45 000 ₸", TxType.EXPENSE, 2300.0, merchant = "Magnum")
        check("Alatau City Bank", "Перевод 5 000 ₸ клиенту банка. Карта *1234", TxType.EXPENSE, 5000.0)
        check("Пополнение", "Пополнение счета на 10 000 ₸. Баланс: 55 000 ₸", TxType.INCOME, 10000.0)
        check("Алатау Сити Банк", "Снятие наличных 20 000 ₸ в банкомате. Остаток 3 000 ₸", TxType.EXPENSE, 20000.0)
        check("Сатып алу", "3 400 ₸ TEST CAFE. Қалдық: 8 000 ₸", TxType.EXPENSE, 3400.0, merchant = "TEST CAFE")
        check("Alatau City Bank", "Төлем: 1 500 ₸, TEST APTEKA. Қолжетімді: 9 000 ₸", TxType.EXPENSE, 1500.0)
        check("Alatau City Bank", "Аударым 7 000 ₸. Карта *1234", TxType.EXPENSE, 7000.0)
        check("Jusan", "Шотыңызға 15 000 ₸ түсті. Қалдық 20 000 ₸", TxType.INCOME, 15000.0)
    }

    @Test fun amount_and_merchant_in_different_fields() {
        check("TEST MINIMARKET", "−1 500 ₸", TxType.EXPENSE, 1500.0, merchant = "TEST MINIMARKET")
        check("Magnum №5", "1 500 ₸", TxType.EXPENSE, 1500.0, merchant = "Magnum")
        check("Списание", "990 ₸ TEST CAFE. Карта *1234", TxType.EXPENSE, 990.0, merchant = "TEST CAFE")
        check("Alatau City Bank", "+5 000 ₸", TxType.INCOME, 5000.0)
    }

    @Test fun a_balance_alone_is_never_an_amount() {
        none("Alatau City Bank", "Баланс: 12 000 ₸")
        none("Alatau City Bank", "Доступно 12 000 ₸ по карте *1234")
        none("Alatau City Bank", "1 500 ₸") // no sign, no merchant
        none("Wallet", "Движение по счету 640 ₸ без подробностей")
        none("TEST", "Ваш долг 640 ₸")
        none("TEST", "Выписка 640 ₸ готова")
    }

    // ---- languages and currencies

    @Test fun other_languages() {
        check(null, "Списання 250,00 ₴ TEST MARKET. Залишок 1 000 ₴", TxType.EXPENSE, 250.0, "UAH")
        check(null, "Аплата 25,40 BYN TEST CAFE. Картка *1234", TxType.EXPENSE, 25.4, "BYN")
        check(null, "To'lov: 45 000 so'm TEST MARKET. Karta *1234", TxType.EXPENSE, 45000.0, "UZS")
        check(null, "Xarid UZS 12 500, TEST. Qoldiq: 90 000 UZS", TxType.EXPENSE, 12500.0, "UZS")
        check(null, "Төлөм 350 сом TEST. Калдык 900 сом", TxType.EXPENSE, 350.0, "KGS")
        check(null, "Ödəniş: 12.50 AZN TEST MARKET. Balans: 40.00 AZN", TxType.EXPENSE, 12.5, "AZN")
        check(null, "Mədaxil: 100 ₼. Kart *1234", TxType.INCOME, 100.0, "AZN")
        check(null, "Գնում 5 000 դրամ TEST. Մնացորդ 9 000 AMD", TxType.EXPENSE, 5000.0, "AMD")
        check(null, "გადახდა 18.90 ₾ TEST. ნაშთი 100 ₾", TxType.EXPENSE, 18.9, "GEL")
        check(null, "TEST MARKET alışveriş 1.250,75 TL. Kart *1234. Bakiye 3.000,00 TL", TxType.EXPENSE, 1250.75, "TRY")
        check(null, "Gelen transfer 500 TL. Bakiye 900 TL", TxType.INCOME, 500.0, "TRY")
        check(null, "Card purchase EUR 12.99 at TEST SHOP. Available 100.00 EUR", TxType.EXPENSE, 12.99, "EUR")
    }

    @Test fun english_payment_followed_by_an_amount() =
        check(null, "Payment 4.20 USD at TEST. Balance 90.00 USD", TxType.EXPENSE, 4.2, "USD", merchant = "TEST")

    // ---- negatives

    @Test fun ads_codes_declined_and_upcoming_are_not_recorded() {
        none("TEST SHOP", "Скидка 30%! Пицца всего за 1 990 ₸")
        none("Банк", "Кредит наличными до 5 000 000 ₸")
        none("TEST PIZZA", "Пицца за 1 990 ₸")
        none(null, "Код 4821 для оплаты 1 050 ₸. Никому не говорите")
        none(null, "Отказ: покупка 1 050 ₸ TEST. Недостаточно средств")
        none(null, "Завтра спишется 2 000 ₸ за подписку")
        none(null, "Alışveriş reddedildi: 100 TL. Kart *1234")
        none(null, "Təsdiq kodu 1234. Ödəniş 10 AZN")
        none(null, "Оплата відхилена 100 ₴. Картка *1234")
    }

    @Test fun work_tracker_and_security_messages_are_not_recorded() {
        val all = listOf(
            "Задача изменена" to "[#10001] Статус изменён на «В работе»",
            "Новый комментарий" to "[#10001] добавил комментарий: оплата 500 ₸ не нужна?",
            "Task updated" to "[#10001] priority changed to 2",
            "Безопасность" to "Новый вход в аккаунт с устройства 12. Если это не вы, смените пароль",
        )
        for ((title, text) in all) {
            none(title, text)
            assertTrue(text, !MessageChecks.looksLikeBankOperation(NotificationFields(title, text)))
        }
    }

    // ---- the strict test for apps nobody vouched for

    private fun strict(text: String, title: String? = null) =
        MessageChecks.looksLikeBankOperation(NotificationFields(title, text))

    @Test fun strict_accepts_a_completed_operation_with_card_or_balance() {
        assertTrue(strict("Покупка 1 250 ₸ TEST. Баланс: 8 400 ₸"))
        assertTrue(strict("Card purchase $12.00 at TEST, card *1234"))
    }

    @Test fun strict_rejects_shops_delivery_taxi_chats_and_ads() {
        listOf(
            "Оплата 2 500 ₸ прошла успешно. Ваш заказ №123 уже готовится",
            "Оплачено 2 500 ₸ картой *1234. Курьер в пути",
            "Поездка завершена. Списано 900 ₸ с карты *1234",
            "Заказ оплачен: 5 000 ₸, карта *1234. Доставка завтра",
            "Your order is confirmed. Paid $20.00 with card *1234",
            "Покупка 500 ₸ в TEST", // no card, no balance
            "Скидки! Покупка от 500 ₸, баланс бонусов 100",
            "я оплатил 500р, скинь мне", // chat
            "Баланс: 500 ₸",
        ).forEach { assertTrue(it, !strict(it)) }
        assertTrue(
            !MessageChecks.looksLikeBankOperation(
                NotificationFields("Маша", "Покупка 500 ₸, карта *1234", messages = listOf("Покупка 500 ₸, карта *1234")),
            ),
        )
    }

    @Test fun deny_list_and_policy() {
        listOf(
            "org.telegram.messenger", "com.whatsapp", "com.android.chrome", "ru.yandex.taxi", "com.google.android.gm",
            "com.atlassian.android.jira.core", "com.example.delivery",
        ).forEach { assertTrue(it, SourcePolicy.isDenied(it)) }
        assertTrue(!SourcePolicy.isDenied("com.newbank.mobile"))
        val on = SourcePolicy.Action.RECORD
        assertEquals(on, SourcePolicy.action(null, knownBank = true, eligible = false))
        assertEquals(SourcePolicy.Action.AUTO_ADD, SourcePolicy.action(null, knownBank = false, eligible = true))
        assertEquals(SourcePolicy.Action.SKIP, SourcePolicy.action(SourceChoice(on = false), knownBank = true, eligible = true))
        assertEquals(on, SourcePolicy.action(SourceChoice(on = true), knownBank = false, eligible = false))
    }

    @Test fun known_banks() {
        listOf("kz.tsb.app24", "kz.kkb.homebank", "ffinbank.MyFreedom", "by.st.priormobile", "kz.kaspi.mobile")
            .forEach { assertTrue(it, PaymentSources.isTransactionSource(it)) }
        assertNull(ChargeParser.merchantFromField("Alatau City Bank"))
        assertNull(ChargeParser.merchantFromField("Алатау Сити Банк"))
    }

    // ---- diagnostics

    @Test fun miss_reasons() {
        assertEquals(MissReason.NO_OPERATION, MessageChecks.missReason("Движение 500 ₸ по счету"))
        assertEquals(MissReason.NOT_COMPLETED, MessageChecks.missReason("Отклонено 500 ₸"))
        assertNull(MessageChecks.missReason("Код 1234 для 500 ₸"))
        assertNull(MessageChecks.missReason("Привет, как дела?"))
        assertNotNull(MessageChecks.missReason("Скидка на всё! 500 ₸"))
    }

    @Test fun sample_mask_hides_digits_names_and_cards() {
        val masked = SampleMask.mask("Перевод 12 500 ₸ от Иван Петров. Карта *1234. Баланс: 90 000 ₸ TEST MINIMARKET, to anna@mail.kz")
        listOf("12", "500", "1234", "Иван", "Петров", "TEST", "MINIMARKET", "anna").forEach {
            assertTrue("$it in $masked", it !in masked)
        }
        assertTrue(masked, masked.startsWith("Перевод ## ### ₸ от Аааа Аааааа. Карта *####. Баланс"))
    }
}

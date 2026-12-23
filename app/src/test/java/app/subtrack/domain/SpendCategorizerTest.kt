package app.subtrack.domain

import app.subtrack.domain.model.Category
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.SpendCategory.*
import app.subtrack.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Test

class SpendCategorizerTest {

    private fun expense(merchant: String, raw: String = "", sub: Boolean = false) =
        SpendCategorizer.categorize(merchant, raw, TxType.EXPENSE, sub)

    private fun income(merchant: String, raw: String = "") =
        SpendCategorizer.categorize(merchant, raw, TxType.INCOME, false)

    @Test fun groceries_pyaterochka() = assertEquals(GROCERIES, expense("Пятёрочка"))
    @Test fun groceries_pyaterochka_latin_descriptor() = assertEquals(GROCERIES, expense("PYATEROCHKA 1234"))
    @Test fun groceries_magnit() = assertEquals(GROCERIES, expense("Магнит"))
    @Test fun magnit_kosmetik_is_beauty() = assertEquals(BEAUTY, expense("Магнит Косметик"))
    @Test fun groceries_vkusvill() = assertEquals(GROCERIES, expense("ВкусВилл"))
    @Test fun groceries_perekrestok_yo() = assertEquals(GROCERIES, expense("Перекрёсток"))
    @Test fun groceries_generic_store_word_loses_to_brand() = assertEquals(GROCERIES, expense("Магазин Магнит"))
    @Test fun cafes_mcdonalds() = assertEquals(CAFES, expense("Макдоналдс"))
    @Test fun cafes_vkusno_i_tochka() = assertEquals(CAFES, expense("Вкусно — и точка"))
    @Test fun cafes_coffee_word() = assertEquals(CAFES, expense("Кофе Хаус"))
    @Test fun cafes_yandex_eda() = assertEquals(CAFES, expense("Яндекс Еда"))
    @Test fun cafes_starbucks() = assertEquals(CAFES, expense("Starbucks"))
    @Test fun cafes_pizza_stem() = assertEquals(CAFES, expense("Папа Джонс пицца"))
    @Test fun taxi_yandex_star_descriptor() = assertEquals(TAXI, expense("YANDEX*TAXI"))
    @Test fun taxi_uber() = assertEquals(TAXI, expense("Uber"))
    @Test fun taxi_citymobil() = assertEquals(TAXI, expense("Ситимобил"))
    @Test fun transport_metro_word() = assertEquals(TRANSPORT, expense("Метро Москвы"))
    @Test fun transport_troika() = assertEquals(TRANSPORT, expense("Тройка"))
    @Test fun metro_cash_and_carry_is_groceries() = assertEquals(GROCERIES, expense("Metro Cash&Carry"))
    @Test fun fuel_lukoil() = assertEquals(FUEL, expense("Лукойл АЗС 77"))
    @Test fun fuel_azs_whole_word() = assertEquals(FUEL, expense("АЗС Роснефть"))
    @Test fun fuel_shell() = assertEquals(FUEL, expense("SHELL"))
    @Test fun marketplaces_ozon() = assertEquals(MARKETPLACES, expense("Ozon"))
    @Test fun marketplaces_wb_short() = assertEquals(MARKETPLACES, expense("WB"))
    @Test fun marketplaces_wildberries() = assertEquals(MARKETPLACES, expense("Wildberries"))
    @Test fun marketplaces_yandex_market() = assertEquals(MARKETPLACES, expense("Яндекс Маркет"))
    @Test fun marketplaces_aliexpress() = assertEquals(MARKETPLACES, expense("AliExpress"))
    @Test fun health_pharmacy() = assertEquals(HEALTH, expense("Аптека Ригла"))
    @Test fun health_clinic() = assertEquals(HEALTH, expense("Клиника Медси"))
    @Test fun mobile_mts_short() = assertEquals(MOBILE_INTERNET, expense("МТС"))
    @Test fun mobile_beeline() = assertEquals(MOBILE_INTERNET, expense("Билайн"))
    @Test fun mobile_phone_topup_from_raw() = assertEquals(MOBILE_INTERNET, expense("Пополнение", "Пополнение телефона 500 ₽"))
    @Test fun utilities_zhkh() = assertEquals(UTILITIES, expense("ЖКХ Москвы"))
    @Test fun utilities_mosenergosbyt() = assertEquals(UTILITIES, expense("Мосэнергосбыт"))
    @Test fun travel_aeroflot() = assertEquals(TRAVEL, expense("Аэрофлот"))
    @Test fun travel_rzd() = assertEquals(TRAVEL, expense("РЖД"))
    @Test fun home_ikea() = assertEquals(HOME, expense("IKEA"))
    @Test fun pets_vet() = assertEquals(PETS, expense("Ветклиника Бетховен"))
    @Test fun entertainment_cinema() = assertEquals(ENTERTAINMENT, expense("Синема Парк"))
    @Test fun entertainment_steam() = assertEquals(ENTERTAINMENT, expense("STEAMGAMES.COM"))
    @Test fun beauty_letoile() = assertEquals(BEAUTY, expense("Л'Этуаль"))
    @Test fun education_skyeng() = assertEquals(EDUCATION, expense("Skyeng"))
    @Test fun gifts_flowers() = assertEquals(GIFTS, expense("Цветы на Тверской"))
    @Test fun transfer_expense_by_merchant() = assertEquals(TRANSFERS, expense("Перевод Ивану И."))
    @Test fun transfer_expense_by_raw_text() = assertEquals(TRANSFERS, expense("Иван И.", "Перевод 5000р Иван И. Баланс"))
    @Test fun cash_atm() = assertEquals(CASH, expense("ATM 12345", "Снятие наличных 5000 ₽"))
    @Test fun fees_commission() = assertEquals(FEES, expense("Комиссия за перевод"))
    @Test fun subscription_flag_overrides() = assertEquals(SUBSCRIPTIONS, expense("Что угодно", sub = true))
    @Test fun subscription_keyword_netflix() = assertEquals(SUBSCRIPTIONS, expense("Netflix"))
    @Test fun unknown_is_other() = assertEquals(OTHER, expense("ИП Сидоров", "Покупка 500р ИП Сидоров"))
    @Test fun unknown_blank_is_other() = assertEquals(OTHER, expense("", ""))
    @Test fun transfer_to_maksim_is_not_taxi() = assertEquals(TRANSFERS, expense("Перевод Максиму Т."))

    @Test fun income_salary() = assertEquals(SALARY, income("Зарплата", "Зачисление зарплаты 85 000р"))
    @Test fun income_advance_is_salary() = assertEquals(SALARY, income("Аванс"))
    @Test fun income_cashback() = assertEquals(CASHBACK, income("Кэшбэк"))
    @Test fun income_cashback_en() = assertEquals(CASHBACK, income("Cashback"))
    @Test fun income_refund() = assertEquals(REFUND, income("Возврат", "Возврат покупки 1 200 ₽"))
    @Test fun income_transfer_ru() = assertEquals(INCOME_TRANSFER, income("Перевод от Ивана И."))
    @Test fun income_transfer_from_en() = assertEquals(INCOME_TRANSFER, income("John", "Received \$200 from John"))
    @Test fun income_topup_is_other() = assertEquals(INCOME_OTHER, income("Пополнение", "Пополнение на 3 000 ₽"))
    @Test fun income_ignores_expense_keywords() = assertEquals(INCOME_OTHER, income("Пятёрочка", "Поступление"))

    @Test fun service_category_mapping() {
        assertEquals(ENTERTAINMENT, SpendCategorizer.fromServiceCategory(Category.VIDEO))
        assertEquals(SUBSCRIPTIONS, SpendCategorizer.fromServiceCategory(Category.AI))
        assertEquals(MOBILE_INTERNET, SpendCategorizer.fromServiceCategory(Category.MOBILE))
        assertEquals(OTHER, SpendCategorizer.fromServiceCategory(Category.OTHER))
    }
}

package app.subtrack.detection

/**
 * Display names for well known merchants whose bank statement descriptor is an all-caps Latin / Cyrillic transliteration
 * ("PYATEROCHKA 1234", "YANDEX*TAXI"). Keys are normalized (lowercase, ё -> е, non letter/digit runs -> one space) and
 * match at the start of the normalized descriptor as whole words; the longest key wins.
 */
object MerchantNames {
    private val NON_ALNUM = Regex("""[^\p{L}\p{N}]+""")

    private val TABLE: Map<String, String> = buildMap {
        fun add(display: String, vararg keys: String) = keys.forEach { put(it, display) }
        add("Яндекс Такси", "yandex taxi", "яндекс такси", "yandextaxi")
        add("Яндекс Go", "yandex go", "яндекс go", "яндекс го")
        add("Яндекс Еда", "yandex eda", "yandex food", "яндекс еда", "yandexeda")
        add("Яндекс Лавка", "yandex lavka", "яндекс лавка")
        add("Яндекс Маркет", "yandex market", "яндекс маркет")
        add("Яндекс Плюс", "yandex plus", "яндекс плюс")
        add("Яндекс Музыка", "yandex music", "яндекс музыка")
        add("Яндекс Драйв", "yandex drive", "яндекс драйв")
        add("Яндекс Путешествия", "yandex travel", "яндекс путешествия")
        add("Яндекс 360", "yandex 360", "яндекс 360")
        add("Кинопоиск", "kinopoisk", "кинопоиск")
        add("Пятёрочка", "pyaterochka", "пятерочка", "5ka")
        add("Магнит Косметик", "magnit kosmetik", "магнит косметик")
        add("Магнит", "magnit", "магнит")
        add("Перекрёсток", "perekrestok", "перекресток")
        add("ВкусВилл", "vkusvill", "вкусвилл")
        add("Лента", "lenta", "лента")
        add("Ашан", "auchan", "ашан")
        add("Дикси", "dixy", "дикси")
        add("О'КЕЙ", "okey", "окей")
        add("Самокат", "samokat", "самокат")
        add("СберМаркет", "sbermarket", "сбермаркет")
        add("Купер", "kuper", "купер")
        add("Чижик", "chizhik", "чижик")
        add("Светофор", "svetofor", "светофор")
        add("Монетка", "monetka", "монетка")
        add("Бристоль", "bristol", "бристоль")
        add("Красное&Белое", "krasnoe beloe", "красное белое")
        add("Metro", "metro cash", "метро cash")
        add("Magnum", "magnum", "магнум")
        add("Макдоналдс", "mcdonalds", "mcdonald", "макдоналдс", "мак дональдс")
        add("KFC", "kfc")
        add("Бургер Кинг", "burger king", "бургер кинг")
        add("Вкусно — и точка", "vkusno i tochka", "вкусно и точка")
        add("Додо Пицца", "dodo pizza", "dodopizza", "додо пицца")
        add("Starbucks", "starbucks", "старбакс")
        add("Subway", "subway", "сабвей")
        add("Теремок", "teremok", "теремок")
        add("Шоколадница", "shokoladnitsa", "шоколадница")
        add("Ростикс", "rostics", "ростикс")
        add("Тануки", "tanuki", "тануки")
        add("Якитория", "yakitoria", "якитория")
        add("Cofix", "cofix", "кофикс")
        add("Surf Coffee", "surf coffee")
        add("Кофемания", "coffeemania", "кофемания")
        add("Ozon", "ozon", "озон")
        add("Wildberries", "wildberries", "вайлдберриз", "wb")
        add("AliExpress", "aliexpress", "алиэкспресс")
        add("Мегамаркет", "megamarket", "мегамаркет")
        add("Авито", "avito", "авито")
        add("Uber", "uber")
        add("Bolt", "bolt")
        add("Ситимобил", "citymobil", "ситимобил")
        add("Делимобиль", "delimobil", "делимобиль")
        add("Whoosh", "whoosh")
        add("Мосгортранс", "mosgortrans", "мосгортранс")
        add("Тройка", "troika", "тройка")
        add("Лукойл", "lukoil", "лукойл")
        add("Газпромнефть", "gazpromneft", "gazprom neft", "газпромнефть", "газпром нефть")
        add("Роснефть", "rosneft", "роснефть")
        add("Татнефть", "tatneft", "татнефть")
        add("Башнефть", "bashneft", "башнефть")
        add("Shell", "shell", "шелл")
        add("МТС", "mts", "мтс")
        add("Билайн", "beeline", "билайн")
        add("МегаФон", "megafon", "мегафон")
        add("Tele2", "tele2", "теле2")
        add("Ростелеком", "rostelecom", "ростелеком")
        add("Yota", "yota", "йота")
        add("Аптека 36,6", "36 6")
        add("Ригла", "rigla", "ригла")
        add("Л'Этуаль", "letoile", "летуаль")
        add("Золотое яблоко", "gold apple", "goldapple", "золотое яблоко")
        add("М.Видео", "mvideo", "м видео")
        add("Эльдорадо", "eldorado", "эльдорадо")
        add("DNS", "dns", "днс")
        add("Спортмастер", "sportmaster", "спортмастер")
        add("Детский мир", "detmir", "детский мир")
        add("IKEA", "ikea", "икеа")
        add("Леруа Мерлен", "leroy merlin", "леруа мерлен", "leroymerlin")
        add("Fix Price", "fix price", "fixprice", "фикс прайс")
        add("Аэрофлот", "aeroflot", "аэрофлот")
        add("РЖД", "rzd", "ржд")
        add("Туту", "tutu", "туту")
        add("Netflix", "netflix")
        add("Spotify", "spotify")
        add("YouTube", "youtube")
        add("Steam", "steam", "steamgames")
        add("PlayStation", "playstation")
        add("Мосэнергосбыт", "mosenergosbyt", "мосэнергосбыт")
        add("Мосводоканал", "mosvodokanal", "мосводоканал")
        add("Kaspi", "kaspi")
        add("Apple", "apple com bill", "itunes com bill")
    }

    private val KEYS_BY_LENGTH: List<String> = TABLE.keys.sortedByDescending { it.length }

    fun normalize(s: String): String = s.lowercase().replace('ё', 'е').replace(NON_ALNUM, " ").trim()

    /** Display name for a known merchant descriptor, or null. */
    fun lookup(raw: String): String? {
        val n = normalize(raw.removePrefix("www.").removePrefix("WWW."))
        if (n.isEmpty()) return null
        for (key in KEYS_BY_LENGTH) {
            if (n.startsWith(key) && (n.length == key.length || n[key.length] == ' ')) return TABLE.getValue(key)
        }
        return null
    }
}

package app.subtrack.domain

import app.subtrack.domain.model.Category
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.SpendCategory.*
import app.subtrack.domain.model.TxType

/**
 * Keyword based categorizer for bank transactions (RU + EN). Pure Kotlin, unit tested.
 *
 * Matching works on normalized text (lowercase, ё -> е, every non letter/digit run -> one space), so
 * "YANDEX*TAXI", "yandex.taxi" and "Яндекс Такси" are all plain word sequences. A keyword matches at a word start
 * (prefix match, so "аптек" covers "аптека", "аптеки"); keywords of up to 4 characters, or starting with "=",
 * must match a whole word ("wb", "азс", "кафе"); "~" forces prefix matching of a short stem ("~пицц").
 * The longest matching keyword wins; brand / strong words are consulted before the weak generic words
 * ("магазин", "shop"). The merchant is checked before the raw text.
 */
object SpendCategorizer {

    private val NON_ALNUM = Regex("""[^\p{L}\p{N}]+""") // must be initialized before the keyword tables below

    fun categorize(merchant: String, rawText: String, type: TxType, isKnownSubscription: Boolean): SpendCategory {
        val m = padded(merchant)
        val r = padded(rawText)
        return when (type) {
            TxType.INCOME -> categorizeIncome(m, r)
            TxType.EXPENSE -> {
                if (isKnownSubscription) return SUBSCRIPTIONS
                find(m, SPECIFIC) ?: find(r, SPECIFIC) ?: find(m, GENERIC) ?: find(r, GENERIC) ?: OTHER
            }
        }
    }

    /** Fallback for a matched catalog service that is not (yet) a tracked subscription. */
    fun fromServiceCategory(category: Category): SpendCategory = when (category) {
        Category.VIDEO, Category.MUSIC, Category.GAMING -> ENTERTAINMENT
        Category.AI, Category.SOFTWARE, Category.CLOUD, Category.NEWS, Category.READING, Category.VPN -> SUBSCRIPTIONS
        Category.FITNESS -> HEALTH
        Category.EDUCATION -> EDUCATION
        Category.SHOPPING -> SHOPPING
        Category.MOBILE -> MOBILE_INTERNET
        Category.OTHER -> OTHER
    }

    // ------------------------------------------------------------------ income

    private val INC_CASHBACK = kws("кэшбэк", "кешбэк", "кэшбек", "кешбек", "cashback", "cash back")
    private val INC_REFUND = kws("возврат", "вернули", "refund", "reversal", "chargeback", "money back", "отмена покупки", "отмена операции")
    private val INC_SALARY = kws("зарплат", "заработн", "аванс", "salary", "payroll", "wages", "премия", "премии", "отпускн", "больничн")
    private val INC_OTHER = kws(
        "пенси", "пособи", "стипенди", "дивиденд", "dividend", "проценты", "процентов", "interest", "страховая выплата",
    )
    private val INC_TRANSFER = kws("перевод", "transfer", "from", "=от", "p2p", "сбп", "sbp", "вам отправил", "вам перевел")

    private fun categorizeIncome(m: String, r: String): SpendCategory {
        for ((list, cat) in INCOME_RULES) {
            if (anyMatch(m, list) || anyMatch(r, list)) return cat
        }
        return INCOME_OTHER
    }

    private val INCOME_RULES: List<Pair<List<Kw>, SpendCategory>> = listOf(
        INC_CASHBACK to CASHBACK,
        INC_REFUND to REFUND,
        INC_SALARY to SALARY,
        INC_OTHER to INCOME_OTHER,
        INC_TRANSFER to INCOME_TRANSFER,
    )

    // ------------------------------------------------------------------ expense tables

    private val SPECIFIC: List<Entry> = buildEntries(
        GROCERIES to kws(
            "пятерочка", "pyaterochka", "5ka", "магнит", "magnit", "перекресток", "perekrestok", "вкусвилл", "vkusvill",
            "лента", "lenta", "ашан", "auchan", "дикси", "dixy", "окей", "okey", "o'key", "билла", "billa", "спар", "spar",
            "азбука вкуса", "azbuka vkusa", "глобус", "globus", "мираторг", "miratorg", "самокат", "samokat",
            "сбермаркет", "sbermarket", "купер", "kuper", "яндекс лавка", "yandex lavka", "светофор", "svetofor",
            "чижик", "chizhik", "красное белое", "krasnoe beloe", "бристоль", "bristol", "винлаб", "winelab",
            "ароматный мир", "монетка", "monetka", "мария ра", "ярче", "yarche", "магнум", "magnum", "galmart",
            "metro cash", "метро cash", "метро кэш", "hyperama", "гипер", "продукт", "grocer",
            "ozon fresh", "озон фреш", "av daily", "fresh market", "фермер", "farmer", "овощи", "фрукты", "мясо", "рыба",
            "молоко", "~хлеб", "бакал", "алкомаркет", "ленточка", "карусель",
        ),
        CAFES to kws(
            "кофе", "coffee", "кафе", "кафетери", "cafe", "ресторан", "restaurant", "макдоналдс", "mcdonald", "мак дональдс",
            "вкусно и точка", "vkusno i tochka", "kfc", "ростикс", "rostics", "бургер", "burger", "subway",
            "сабвей", "додо пицца", "dodo pizza", "dodopizza", "~пицц", "pizza", "суши", "sushi", "теремок", "teremok",
            "шоколадница", "shokoladnitsa", "starbucks", "старбакс", "кофемания", "coffeemania", "cofix", "кофикс",
            "surf coffee", "stars coffee", "бар", "паб", "pub", "столов", "буфет", "кулинария", "яндекс еда", "yandex eda",
            "yandex food", "delivery club", "деливери клаб", "тануки", "tanuki", "якитория", "yakitoria", "чайхона",
            "il patio", "иль патио", "хинкал", "шаурма", "shawarma", "донер", "doner", "бублик", "кондитерск", "пекарн",
            "bakery", "кофейн", "coffee house", "krispy", "dunkin", "baskin", "мороженое", "ice cream", "чебурек",
            "хлеб насущный", "кальян", "hookah", "лаунж", "lounge", "траттория", "trattoria", "паста", "wok", "вок",
            "гриль", "grill", "стейк", "steak", "фудкорт", "food court", "ресто", "food", "еда", "пельмен", "bubble tea",
            "бабл ти", "пончик", "ponchik",
        ),
        TRANSPORT to kws(
            "метро", "metro", "мосгортранс", "mosgortrans", "тройка", "troika", "аэроэкспресс", "aeroexpress", "цппк",
            "пригородн", "автобус", "маршрутк", "транспорт", "transport", "парковк", "parking", "паркинг",
            "платон", "автодор", "каршеринг", "carsharing", "яндекс драйв", "yandex drive", "делимобиль", "delimobil",
            "ситидрайв", "citydrive", "belkacar", "белка кар", "whoosh", "вуш", "urent", "юрент", "подорожник",
            "podorozhnik", "метрополитен", "strelka", "велобайк", "velobike", "трамвай", "троллейбус",
            "tram", "мцк", "мцд", "шиномонтаж", "автомойк", "car wash", "автосервис", "автозапчаст", "autodoc", "emex",
            "эмекс", "осаго", "каско", "техосмотр", "bike",
        ),
        TAXI to kws(
            "яндекс такси", "yandex taxi", "yandex go", "яндекс go", "яндекс го", "uber", "bolt", "ситимобил", "citymobil",
            "такси", "taxi", "indrive", "индрайв", "indriver", "gett", "гетт", "везет", "vezet", "rutaxi", "ру такси",
            "максим такси", "maxim taxi", "didi", "лимузин", "limousine", "трансфер", "ямобиль", "taxsee", "yango", "янго",
            "free now", "freenow",
        ),
        FUEL to kws(
            "азс", "azs", "лукойл", "lukoil", "газпромнефть", "газпром нефть", "gazpromneft", "gazprom neft", "роснефть",
            "rosneft", "shell", "шелл", "татнефть", "tatneft", "башнефть", "bashneft", "несте", "neste", "teboil", "тебойл",
            "бензин", "топливо", "fuel", "gas station", "petrol", "bp", "esso", "экка", "ekka", "заправк", "заправочн",
            "тнк", "tnk", "славнефть", "slavneft", "сургутнефтегаз", "kazmunaigas", "казмунайгаз", "helios", "гелиос",
            "sinooil", "sinopec", "опти", "трасса", "trassa", "нефтьмагистраль", "автозаправ", "gasoline", "chevron",
            "exxon", "дизель", "diesel", "газовая заправка", "электрозаправ", "ev charge", "evcharge", "supercharger",
        ),
        MARKETPLACES to kws(
            "ozon", "озон", "wildberries", "вайлдберриз", "вайлдберис", "=wb", "wb bank", "яндекс маркет", "yandex market",
            "aliexpress", "алиэкспресс", "али экспресс", "ali express", "мегамаркет", "megamarket", "сбермегамаркет",
            "amazon", "ebay", "etsy", "temu", "joom", "авито", "avito", "юла", "kazanexpress", "kaspi магазин", "kaspi shop",
            "маркетплейс", "marketplace", "taobao", "shein",
        ),
        HEALTH to kws(
            "аптека", "аптек", "apteka", "36 6", "ригла", "rigla", "асна", "asna", "озерки", "горздрав", "gorzdrav",
            "планета здоровья", "еаптека", "eapteka", "здравсити", "zdravcity", "невис", "nevis", "клиника", "клиник", "clinic",
            "медицин", "medical", "поликлиник", "больниц", "hospital", "стоматолог", "dental", "dentist", "~зубн", "инвитро",
            "invitro", "гемотест", "gemotest", "кдл", "helix", "хеликс", "медси", "medsi", "sm clinic", "доктор", "doctor",
            "лаборатор", "laborator", "оптика", "optika", "optic", "мед центр", "медцентр", "фитнес", "fitness",
            "world class", "ворлд класс", "xfit", "x fit", "спортклуб", "gym", "тренажерн", "бассейн", "pool", "yoga", "йога",
            "pharmacy", "drugstore", "лекарств", "витамин", "vitamin", "очки", "линзы", "lenses", "терапевт", "therapist",
            "психолог", "psycholog", "массаж", "massage", "ортопед", "orthop", "~врач", "сберздоровье", "сбер здоровье",
            "яндекс здоровье", "telemed", "здоровье", "health",
        ),
        BEAUTY to kws(
            "летуаль", "л этуаль", "letoile", "золотое яблоко", "gold apple", "goldapple", "рив гош", "rivegauche", "rive gauche",
            "иль де ботэ", "ile de beaute", "подружка", "podruzhka", "магнит косметик", "салон красот", "beauty salon",
            "парикмахер", "барбершоп", "barbershop", "barber", "маникюр", "manicure", "nail", "~ногт", "космет", "cosmet",
            "beauty", "спа", "spa", "брови", "lash", "ресниц", "эпиляц", "sephora", "сефора", "kiko", "oriflame", "орифлэйм",
            "avon", "эйвон", "faberlic", "фаберлик", "красот", "стрижк", "haircut", "hair", "pedicure", "педикюр",
            "косметолог", "тату", "tattoo", "парфюм", "perfume", "parfum",
        ),
        ENTERTAINMENT to kws(
            "кино", "cinema", "кинотеатр", "киномакс", "kinomax", "синема парк", "cinema park", "формула кино",
            "formula kino", "каро", "karo", "афиша", "afisha", "тикетлэнд", "ticketland", "kassir", "кассир", "concert",
            "концерт", "театр", "theatre", "theater", "музей", "museum", "steam", "steamgames", "playstation", "psn", "xbox",
            "nintendo", "epic games", "wargaming", "games", "gaming", "игры", "боулинг", "bowling", "квест", "quest",
            "караоке", "karaoke", "аквапарк", "aquapark", "парк развлечений", "зоопарк", "каток", "бильярд", "billiard",
            "ночной клуб", "night club", "nightclub", "донат", "roblox", "genshin", "hoyoverse", "valve", "supercell",
            "blizzard", "ubisoft", "ea games", "twitch", "литрес", "litres", "букмейт", "цирк", "circus", "планетарий",
            "выставка", "exhibition", "фестиваль", "festival", "лазертаг", "lasertag", "пейнтбол", "paintball",
            "батутн", "trampoline", "развлечен", "entertainment", "лотере", "lottery", "букмекер", "1xbet", "fonbet", "фонбет",
        ),
        SUBSCRIPTIONS to kws(
            "подписк", "subscription", "яндекс плюс", "yandex plus", "кинопоиск", "kinopoisk", "ivi", "иви", "okko", "окко",
            "wink", "premier", "more tv", "netflix", "spotify", "youtube", "google one", "google play", "icloud",
            "apple com bill", "itunes", "app store", "appstore", "microsoft 365", "office 365", "adobe", "chatgpt", "openai",
            "claude", "anthropic", "midjourney", "notion", "github", "dropbox", "telegram premium", "вк музыка", "vk music",
            "vk combo", "vk play", "boosty", "бусти", "patreon", "сберпрайм", "сбер прайм", "sberprime", "мтс premium",
            "t bank pro", "т банк pro", "яндекс музыка", "yandex music", "звук", "zvuk", "bookmate", "mubi", "crunchyroll",
            "disney", "hbo", "apple music", "tidal", "deezer", "nordvpn", "expressvpn", "vpn", "kaspersky", "касперск",
            "dr web", "доктор веб", "membership", "premium", "премиум", "автопродлен", "autorenew", "auto renew",
            "recurring", "ежемесячн", "canva", "figma", "slack", "zoom", "cursor", "perplexity", "gemini", "grok",
            "яндекс 360", "yandex 360", "яндекс диск", "yandex disk", "амедиатека", "amediateka", "premier one", "kion",
            "megogo", "мегого", "tvzavr",
        ),
        MOBILE_INTERNET to kws(
            "мтс", "mts", "билайн", "beeline", "мегафон", "megafon", "теле2", "tele2", "tele 2", "ростелеком", "rostelecom",
            "yota", "йота", "t mobile", "т мобайл", "сбермобайл", "sbermobile", "=мотив", "дом ру", "dom ru",
            "эр телеком", "er telecom", "домашний интернет", "мобильный интернет", "мобильная связь", "internet provider",
            "интернет провайдер", "связь", "kcell", "altel", "киевстар", "kyivstar", "vodafone", "a1", "wifi", "оператор связи",
            "тариф", "tariff", "mobile top", "пополнение телефон", "оплата телефон", "ттк", "ttk", "акадо", "akado",
            "нетбайнет", "netbynet", "мгтс", "mgts",
        ),
        UTILITIES to kws(
            "жкх", "жку", "мосэнергосбыт", "mosenergosbyt", "мосводоканал", "mosvodokanal", "мосгаз", "mosgaz", "еирц", "eirc",
            "мособлеирц", "энергосбыт", "водоканал", "теплосеть", "межрегионгаз", "коммунал", "квартплат", "электроэнерг",
            "электричество", "отоплени", "вывоз мусора", "капремонт", "kapremont", "тсж", "тсн", "пик комфорт", "pik comfort",
            "госуслуг", "gosuslugi", "налог", "tax", "штраф", "гибдд", "газоснабжен", "водоснабжен", "утилит", "utility",
            "utilities", "electricity", "управляющая компания", "жилищн", "домофон", "пени", "пеня", "ленэнерго", "мрск",
            "россети", "rosseti", "горгаз", "теплоэнерго", "водоотвед",
        ),
        TRAVEL to kws(
            "аэрофлот", "aeroflot", "s7", "pobeda", "=победа", "уральские авиалинии", "utair", "ютэйр", "aviasales",
            "авиасейлс", "туту", "tutu", "островок", "ostrovok", "booking", "букинг", "airbnb", "hotel", "отель", "гостиниц",
            "hostel", "хостел", "ржд", "rzd", "яндекс путешествия", "yandex travel", "ozon travel", "суточно", "sutochno",
            "tvil", "trip", "tripadvisor", "emirates", "turkish airlines", "авиабилет", "aviabilet", "airlines", "airline",
            "airways", "flight", "вокзал", "аэропорт", "airport", "туроператор", "level travel", "coral travel", "anex",
            "pegas", "sunmar", "туристическ", "travel", "tour", "экскурси", "виза", "visa center", "курорт", "resort",
            "санатори", "пансионат", "отдых", "горнолыжн", "кемпинг", "апартамент", "аренда жилья", "посуточн", "kayak",
            "expedia", "skyscanner", "ryanair", "wizz", "lufthansa", "qatar airways", "etihad", "flydubai", "air arabia",
            "air astana", "эйр астана", "qazaq air", "belavia", "белавиа", "red wings",
        ),
        EDUCATION to kws(
            "~школ", "school", "университет", "university", "институт", "курсы", "course", "skillbox", "skyeng",
            "скайэнг", "яндекс практикум", "yandex practicum", "практикум", "geekbrains", "нетология", "netology", "учебник",
            "coursera", "udemy", "stepik", "duolingo", "дуолинго", "репетитор", "tutor", "детский сад", "детсад", "кружок",
            "образован", "education", "лингвист", "language school", "учеба", "lesson", "~урок", "обучен", "academy",
            "академия", "колледж", "college", "гимназ", "лицей", "lyceum", "секция", "bootcamp", "hexlet", "хекслет",
            "otus", "отус", "foxford", "фоксфорд", "учи ру", "uchi ru", "умскул", "umschool", "тетрад", "канцеляр",
            "канцтовар", "читай город", "chitai gorod", "book24", "книжн", "bookstore",
        ),
        PETS to kws(
            "зоомагазин", "zoo", "зоо", "петшоп", "petshop", "pet shop", "ветеринар", "vet clinic", "ветклиник", "vetklinika",
            "бетховен", "четыре лапы", "4 лапы", "petstory", "~корм", "pets", "pet", "груминг", "grooming", "ветаптек",
            "aquarium", "аквариум", "зоотовар", "зоомир", "zoomir", "зоозавр", "zoozavr",
        ),
        HOME to kws(
            "ikea", "икеа", "леруа", "leroy", "castorama", "obi", "оби", "петрович", "petrovich", "максидом", "maxidom",
            "hoff", "хофф", "askona", "аскона", "fix price", "фикс прайс", "fixprice", "ремонт", "стройматериал",
            "строительн", "hardware", "мебель", "furniture", "сантехник", "хозтовар", "хозяйственн", "все инструменты",
            "всеинструменты", "уборк", "клининг", "cleaning", "химчистка", "прачечн", "laundry", "строй", "огород", "garden",
            "interior", "интерьер", "декор", "decor", "текстиль", "посуда", "tableware", "ковры", "carpet", "шторы",
            "curtain", "~ламп", "lamp", "светильник", "электротовар", "лемана", "lemana", "аренда квартиры", "арендная плата",
            "rent", "ипотек", "mortgage", "аренда", "найм", "locksmith", "слесарь", "plumber",
        ),
        GIFTS to kws(
            "подарок", "подарки", "gift", "gifts", "цветы", "цветов", "flowers", "florist", "букет", "bouquet", "flowwow",
            "флаувау", "ювелир", "jewelry", "jewel", "sunlight", "санлайт", "открытк", "благотвор", "charity",
            "пожертвован", "donation", "подарочн", "gift card", "giftcard", "свадьб", "wedding", "шары", "balloon",
            "сувенир", "souvenir", "игрушк", "toys", "lego", "лего", "hamleys", "хэмлис",
        ),
        TRANSFERS to kws(
            "перевод", "transfer", "p2p", "сбп", "sbp", "на карту", "по номеру телефона", "wire", "western union",
            "золотая корона", "korona pay", "unistream", "юнистрим", "внешний перевод", "межбанк", "interbank",
            "перечислен", "remittance", "swift", "money transfer", "moneygram", "payeer", "webmoney", "qiwi", "киви",
            "yoomoney", "юмани", "яндекс деньги", "перевел",
        ),
        CASH to kws(
            "снятие наличных", "снятие", "withdrawal", "withdraw", "cash withdrawal", "наличн", "atm", "банкомат", "bankomat",
            "cash", "выдача наличных", "cash out", "cashout", "наличка", "налички", "cash advance",
        ),
        FEES to kws(
            "комиссия", "комисси", "commission", "fee", "fees", "плата за обслуживание", "обслуживание карты", "годовое обслуживание",
            "смс информирование", "sms информирование", "sms info", "штрафная", "penalty", "платеж за услугу",
            "service charge", "monthly fee", "annual fee", "overdraft", "овердрафт", "процент за",
        ),
    )

    private val GENERIC: List<Entry> = buildEntries(
        GROCERIES to kws("супермаркет", "supermarket", "гипермаркет", "hypermarket", "минимаркет", "minimarket", "продукты"),
        SHOPPING to kws(
            "м видео", "mvideo", "эльдорадо", "eldorado", "dns", "днс", "ситилинк", "citilink", "техносила", "technosila",
            "restore", "zara", "h m", "uniqlo", "lamoda", "ламода", "gloria jeans", "глория джинс", "ostin", "остин", "befree",
            "love republic", "sela", "concept club", "спортмастер", "sportmaster", "декатлон", "decathlon", "кари", "kari",
            "zenden", "ecco", "ccc", "бутик", "boutique", "одежда", "clothes", "clothing", "обувь", "shoes", "fashion",
            "магазин", "shop", "store", "mall", "торговый центр", "трц", "тц", "аутлет", "outlet", "универмаг",
            "метрополис", "metropolis", "афимолл", "afimall", "мега", "kupivip", "купивип", "pull bear", "bershka",
            "stradivarius", "massimo dutti", "reserved", "mango", "colin s", "lc waikiki", "waikiki", "defacto",
            "терранова", "terranova", "familia", "familiya", "спорт", "sport", "nike", "adidas", "puma", "reebok",
            "new balance", "intersport", "интерспорт", "электроник", "техника", "gadget", "гаджет", "apple store",
            "re store", "xiaomi", "сяоми", "huawei", "хуавей", "ноутбук", "компьютер", "computer", "смартфон",
            "детский мир", "detmir", "аксессуар", "~сумк", "часы",
        ),
    )

    // ------------------------------------------------------------------ matching internals

    private class Kw(val text: String, val whole: Boolean)
    private class Entry(val kw: Kw, val category: SpendCategory)


    private fun norm(s: String): String = s.lowercase().replace('ё', 'е').replace(NON_ALNUM, " ").trim()

    private fun padded(s: String): String = " ${norm(s)} "

    private fun kws(vararg words: String): List<Kw> = words.mapNotNull { w ->
        val forcedWhole = w.startsWith("=")
        val forcedPrefix = w.startsWith("~")
        val n = norm(w.trimStart('=', '~'))
        if (n.isEmpty()) null else Kw(n, forcedWhole || (!forcedPrefix && n.length <= 4))
    }

    private fun buildEntries(vararg groups: Pair<SpendCategory, List<Kw>>): List<Entry> =
        groups.flatMap { (cat, list) -> list.map { Entry(it, cat) } }
            .distinctBy { it.kw.text to it.kw.whole }
            .sortedByDescending { it.kw.text.length } // stable: table order breaks ties

    private fun find(padded: String, entries: List<Entry>): SpendCategory? {
        for (e in entries) if (matches(padded, e.kw)) return e.category
        return null
    }

    private fun anyMatch(padded: String, list: List<Kw>): Boolean = list.any { matches(padded, it) }

    private fun matches(padded: String, kw: Kw): Boolean {
        val needle = " ${kw.text}"
        var from = 0
        while (true) {
            val i = padded.indexOf(needle, from)
            if (i < 0) return false
            if (!kw.whole) return true
            val end = i + needle.length
            if (end >= padded.length || padded[end] == ' ') return true
            from = i + 1
        }
    }
}

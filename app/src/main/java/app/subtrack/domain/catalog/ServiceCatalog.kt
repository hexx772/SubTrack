package app.subtrack.domain.catalog

import app.subtrack.domain.model.BillingCycle
import app.subtrack.domain.model.Category
import app.subtrack.domain.model.PeriodUnit

data class KnownService(
    val key: String,
    val name: String,
    val category: Category,
    val color: Long,
    val packageNames: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val defaultPrice: Double? = null,
    val defaultCurrency: String? = null,
    val defaultCycle: BillingCycle = BillingCycle(),
    val url: String = "",
    val manageUrl: String = "",
)

object ServiceCatalog {
    private val YEARLY = BillingCycle(1, PeriodUnit.YEAR)

    private fun svc(
        key: String, name: String, category: Category, color: Long,
        pkgs: List<String> = emptyList(), kw: List<String> = emptyList(),
        price: Double? = null, cur: String? = null, cycle: BillingCycle = BillingCycle(),
        url: String = "", manage: String = "",
    ) = KnownService(
        key = key, name = name, category = category, color = color, packageNames = pkgs,
        keywords = (kw + name.lowercase()).distinct(), defaultPrice = price, defaultCurrency = cur,
        defaultCycle = cycle, url = url, manageUrl = manage,
    )

    val all: List<KnownService> = listOf(
        // Video
        svc("netflix", "Netflix", Category.VIDEO, 0xFFE50914, listOf("com.netflix.mediaclient"), listOf("netflix.com", "нетфликс"), 15.49, "USD", url = "https://www.netflix.com", manage = "https://www.netflix.com/youraccount"),
        svc("youtube_premium", "YouTube Premium", Category.VIDEO, 0xFFFF0000, listOf("com.google.android.youtube"), listOf("youtube premium", "youtubepremium", "youtube music premium", "ютуб премиум", "youtube"), 13.99, "USD", url = "https://www.youtube.com/premium", manage = "https://www.youtube.com/paid_memberships"),
        svc("disney_plus", "Disney+", Category.VIDEO, 0xFF113CCF, listOf("com.disney.disneyplus"), listOf("disney plus", "disneyplus", "disney+", "дисней"), 13.99, "USD", url = "https://www.disneyplus.com"),
        svc("hbo_max", "Max", Category.VIDEO, 0xFF002BE7, listOf("com.wbd.stream"), listOf("hbo max", "hbomax", "max.com"), 16.99, "USD", url = "https://www.max.com"),
        svc("prime_video", "Amazon Prime", Category.VIDEO, 0xFF00A8E1, listOf("com.amazon.avod.thirdpartyclient"), listOf("amazon prime", "prime video", "amzn prime", "primevideo", "амазон прайм"), 14.99, "USD", url = "https://www.amazon.com/prime"),
        svc("apple_tv", "Apple TV+", Category.VIDEO, 0xFF1D1D1F, listOf("com.apple.atve.androidtv.appletv"), listOf("apple tv", "apple tv+", "appletv"), 9.99, "USD", url = "https://tv.apple.com"),
        svc("hulu", "Hulu", Category.VIDEO, 0xFF1CE783, listOf("com.hulu.plus"), listOf("hulu.com", "hulu"), 9.99, "USD", url = "https://www.hulu.com"),
        svc("paramount_plus", "Paramount+", Category.VIDEO, 0xFF0064FF, listOf("com.cbs.app"), listOf("paramount+", "paramount plus", "paramountplus"), 11.99, "USD"),
        svc("crunchyroll", "Crunchyroll", Category.VIDEO, 0xFFF47521, listOf("com.crunchyroll.crunchyroid"), listOf("crunchyroll", "крантчиролл"), 7.99, "USD", url = "https://www.crunchyroll.com"),
        svc("twitch", "Twitch", Category.VIDEO, 0xFF9146FF, listOf("tv.twitch.android.app"), listOf("twitch", "твич"), 4.99, "USD", url = "https://www.twitch.tv"),
        svc("kinopoisk", "Kinopoisk", Category.VIDEO, 0xFFFF6600, listOf("ru.kinopoisk"), listOf("кинопоиск", "kinopoisk", "kinopoisk.ru"), 299.0, "RUB", url = "https://hd.kinopoisk.ru"),
        svc("okko", "Okko", Category.VIDEO, 0xFF6A2BD9, listOf("ru.more.play"), listOf("okko", "окко", "okko.tv"), 399.0, "RUB", url = "https://okko.tv"),
        svc("ivi", "ivi", Category.VIDEO, 0xFFEE1D4B, listOf("ru.ivi.client"), listOf("ivi.ru", "иви", "ivi"), 399.0, "RUB", url = "https://www.ivi.ru"),
        svc("start", "START", Category.VIDEO, 0xFFFF2D55, listOf("ru.start.androidmobile"), listOf("start.ru", "старт"), 399.0, "RUB", url = "https://start.ru"),
        svc("wink", "Wink", Category.VIDEO, 0xFFE4002B, listOf("ru.rt.video.app.mobile"), listOf("wink", "винк", "wink.ru", "rostelecom"), 299.0, "RUB", url = "https://wink.ru"),
        svc("premier", "Premier", Category.VIDEO, 0xFFFF5B00, listOf("ru.premier.android"), listOf("premier.one", "премьер", "premier"), 299.0, "RUB", url = "https://premier.one"),
        svc("kion", "KION", Category.VIDEO, 0xFFFF4E00, listOf("ru.mts.mtstv"), listOf("kion", "кион"), 299.0, "RUB", url = "https://kion.ru"),
        svc("rutube", "Rutube Plus", Category.VIDEO, 0xFF100033, listOf("ru.rutube.app"), listOf("rutube", "рутуб"), 199.0, "RUB"),
        // Music
        svc("spotify", "Spotify", Category.MUSIC, 0xFF1DB954, listOf("com.spotify.music"), listOf("spotify", "спотифай", "spotify.com"), 11.99, "USD", url = "https://www.spotify.com", manage = "https://www.spotify.com/account"),
        svc("apple_music", "Apple Music", Category.MUSIC, 0xFFFA243C, listOf("com.apple.android.music"), listOf("apple music", "applemusic", "itunes"), 10.99, "USD", url = "https://music.apple.com"),
        svc("youtube_music", "YouTube Music", Category.MUSIC, 0xFFFF0033, listOf("com.google.android.apps.youtube.music"), listOf("youtube music", "ютуб мьюзик"), 10.99, "USD"),
        svc("yandex_music", "Yandex Music", Category.MUSIC, 0xFFFFCC00, listOf("ru.yandex.music"), listOf("яндекс музыка", "yandex music", "yandex*music"), 299.0, "RUB"),
        svc("vk_music", "VK Music", Category.MUSIC, 0xFF0077FF, listOf("com.vk.vkmusic"), listOf("vk музыка", "vk music", "boom", "вк музыка", "vk*music"), 269.0, "RUB", url = "https://vk.com/music"),
        svc("zvuk", "Zvuk", Category.MUSIC, 0xFF7B2FF7, listOf("ru.sberdevices.zvuk"), listOf("звук", "zvuk", "sber zvuk", "сберзвук"), 249.0, "RUB"),
        svc("deezer", "Deezer", Category.MUSIC, 0xFFA238FF, listOf("deezer.android.app"), listOf("deezer", "дизер"), 10.99, "USD"),
        svc("tidal", "TIDAL", Category.MUSIC, 0xFF000000, listOf("com.aspiro.tidal"), listOf("tidal"), 10.99, "USD"),
        svc("soundcloud", "SoundCloud Go", Category.MUSIC, 0xFFFF5500, listOf("com.soundcloud.android"), listOf("soundcloud", "саундклауд"), 9.99, "USD"),
        // Yandex / Russia ecosystem
        svc("yandex_plus", "Yandex Plus", Category.VIDEO, 0xFF7B3DF5, listOf("ru.yandex.searchplugin"), listOf("яндекс плюс", "yandex plus", "yandex*plus", "yandex.plus", "плюс мульти", "yandexplus"), 399.0, "RUB", url = "https://plus.yandex.ru"),
        svc("sber_prime", "SberPrime", Category.SHOPPING, 0xFF21A038, listOf("ru.sberbankmobile"), listOf("сбер прайм", "sberprime", "сберпрайм", "sber prime", "sberprime"), 299.0, "RUB"),
        svc("ozon_premium", "Ozon Premium", Category.SHOPPING, 0xFF005BFF, listOf("ru.ozon.app.android"), listOf("ozon premium", "озон премиум", "ozon", "озон"), 199.0, "RUB", url = "https://www.ozon.ru"),
        svc("wb_club", "WB Club", Category.SHOPPING, 0xFFCB11AB, listOf("com.wildberries.ru"), listOf("wb клуб", "wb club", "wildberries", "вайлдберриз"), 149.0, "RUB"),
        svc("megamarket", "Megamarket", Category.SHOPPING, 0xFF8654CC, listOf("ru.sbermarket.sbermegamarket"), listOf("мегамаркет", "megamarket"), 199.0, "RUB"),
        svc("yandex_go", "Yandex Go", Category.OTHER, 0xFFFC3F1D, listOf("ru.yandex.taxi"), listOf("яндекс go", "yandex go", "yandex.taxi", "яндекс такси"), 199.0, "RUB"),
        svc("tinkoff_pro", "T-Bank Pro", Category.OTHER, 0xFFFFDD2D, listOf("com.idamob.tinkoff.android"), listOf("тинькофф про", "т-банк pro", "tinkoff pro", "tinkoff", "т-банк"), 199.0, "RUB"),
        svc("mts_premium", "MTS Premium", Category.MOBILE, 0xFFE30611, listOf("ru.mts.mymts"), listOf("мтс премиум", "mts premium", "мтс", "mts"), 299.0, "RUB"),
        svc("telegram_premium", "Telegram Premium", Category.SOFTWARE, 0xFF26A5E4, listOf("org.telegram.messenger"), listOf("telegram premium", "телеграм премиум", "telegram", "телеграм"), 4.99, "USD", url = "https://telegram.org"),
        svc("vk_combo", "VK Combo", Category.SOFTWARE, 0xFF0077FF, listOf("com.vkontakte.android"), listOf("vk combo", "вк комбо", "vk коммьюнити", "vk"), 249.0, "RUB"),
        svc("litres", "Litres", Category.READING, 0xFFE8383D, listOf("ru.litres.android"), listOf("литрес", "litres", "litres.ru"), 399.0, "RUB", url = "https://www.litres.ru"),
        svc("mybook", "MyBook", Category.READING, 0xFF1B87E5, listOf("ru.mybook"), listOf("mybook", "майбук"), 399.0, "RUB"),
        svc("bookmate", "Bookmate", Category.READING, 0xFFFF6A00, emptyList(), listOf("bookmate", "букмейт", "яндекс книги", "yandex books"), 299.0, "RUB"),
        // Gaming
        svc("playstation_plus", "PlayStation Plus", Category.GAMING, 0xFF003791, listOf("com.scee.psxandroid"), listOf("playstation plus", "ps plus", "psn", "playstation"), 9.99, "USD", url = "https://www.playstation.com"),
        svc("xbox_game_pass", "Xbox Game Pass", Category.GAMING, 0xFF107C10, listOf("com.microsoft.xboxone.smartglass", "com.gamepass"), listOf("xbox game pass", "game pass", "gamepass", "xbox"), 14.99, "USD", url = "https://www.xbox.com"),
        svc("nintendo_online", "Nintendo Switch Online", Category.GAMING, 0xFFE60012, listOf("com.nintendo.znca"), listOf("nintendo switch online", "nintendo"), 19.99, "USD", YEARLY),
        svc("ea_play", "EA Play", Category.GAMING, 0xFFFF4747, listOf("com.ea.gp.eaplay"), listOf("ea play", "ea.com"), 5.99, "USD"),
        svc("geforce_now", "GeForce NOW", Category.GAMING, 0xFF76B900, listOf("com.nvidia.geforcenow"), listOf("geforce now", "geforcenow", "nvidia"), 9.99, "USD"),
        svc("discord_nitro", "Discord Nitro", Category.GAMING, 0xFF5865F2, listOf("com.discord"), listOf("discord nitro", "discord", "дискорд"), 9.99, "USD"),
        svc("roblox_premium", "Roblox Premium", Category.GAMING, 0xFF232527, listOf("com.roblox.client"), listOf("roblox", "роблокс"), 4.99, "USD"),
        // AI
        svc("chatgpt_plus", "ChatGPT Plus", Category.AI, 0xFF10A37F, listOf("com.openai.chatgpt"), listOf("chatgpt", "openai", "чатгпт"), 20.0, "USD", url = "https://chat.openai.com"),
        svc("claude_pro", "Claude Pro", Category.AI, 0xFFD97757, listOf("com.anthropic.claude"), listOf("claude pro", "anthropic", "claude.ai", "claude"), 20.0, "USD", url = "https://claude.ai"),
        svc("gemini_advanced", "Google AI Pro", Category.AI, 0xFF4285F4, listOf("com.google.android.apps.bard"), listOf("google ai pro", "gemini advanced", "gemini", "google one ai"), 19.99, "USD"),
        svc("perplexity_pro", "Perplexity Pro", Category.AI, 0xFF20808D, listOf("ai.perplexity.app.android"), listOf("perplexity"), 20.0, "USD"),
        svc("midjourney", "Midjourney", Category.AI, 0xFF1C1C1C, emptyList(), listOf("midjourney"), 10.0, "USD"),
        svc("github_copilot", "GitHub Copilot", Category.AI, 0xFF24292F, listOf("com.github.android"), listOf("github copilot", "copilot", "github"), 10.0, "USD"),
        // Software / productivity
        svc("microsoft_365", "Microsoft 365", Category.SOFTWARE, 0xFFD83B01, listOf("com.microsoft.office.officehubrow"), listOf("microsoft 365", "office 365", "microsoft*", "microsoft", "офис 365"), 99.99, "USD", YEARLY, url = "https://www.microsoft.com/microsoft-365"),
        svc("adobe_cc", "Adobe Creative Cloud", Category.SOFTWARE, 0xFFFA0F00, listOf("com.adobe.creativecloud"), listOf("adobe", "creative cloud", "адоб"), 59.99, "USD", url = "https://www.adobe.com"),
        svc("notion", "Notion", Category.SOFTWARE, 0xFF000000, listOf("notion.id"), listOf("notion", "ноушен"), 10.0, "USD"),
        svc("evernote", "Evernote", Category.SOFTWARE, 0xFF00A82D, listOf("com.evernote"), listOf("evernote"), 14.99, "USD"),
        svc("todoist", "Todoist", Category.SOFTWARE, 0xFFE44332, listOf("com.todoist"), listOf("todoist"), 4.0, "USD"),
        svc("canva", "Canva Pro", Category.SOFTWARE, 0xFF00C4CC, listOf("com.canva.editor"), listOf("canva", "канва"), 12.99, "USD"),
        svc("1password", "1Password", Category.SOFTWARE, 0xFF0572EC, listOf("com.onepassword.android"), listOf("1password"), 2.99, "USD"),
        svc("bitwarden", "Bitwarden", Category.SOFTWARE, 0xFF175DDC, listOf("com.x8bit.bitwarden"), listOf("bitwarden"), 10.0, "USD", YEARLY),
        svc("duolingo", "Duolingo Super", Category.EDUCATION, 0xFF58CC02, listOf("com.duolingo"), listOf("duolingo", "дуолинго"), 6.99, "USD", url = "https://www.duolingo.com"),
        svc("coursera", "Coursera Plus", Category.EDUCATION, 0xFF0056D2, listOf("org.coursera.android"), listOf("coursera"), 59.0, "USD"),
        svc("skillbox", "Skillbox", Category.EDUCATION, 0xFF00D3C6, emptyList(), listOf("skillbox", "скиллбокс"), 2000.0, "RUB"),
        svc("yandex_practicum", "Yandex Practicum", Category.EDUCATION, 0xFFFFDB4D, emptyList(), listOf("практикум", "yandex practicum"), 3500.0, "RUB"),
        // Cloud
        svc("icloud", "iCloud+", Category.CLOUD, 0xFF3693F3, listOf("com.apple.android.icloud"), listOf("icloud", "apple.com/bill", "apple services", "apple.com"), 0.99, "USD"),
        svc("google_one", "Google One", Category.CLOUD, 0xFF4285F4, listOf("com.google.android.apps.subscriptions.red"), listOf("google one", "google storage", "google*one", "google play", "google"), 1.99, "USD", manage = "https://one.google.com"),
        svc("dropbox", "Dropbox", Category.CLOUD, 0xFF0061FF, listOf("com.dropbox.android"), listOf("dropbox"), 11.99, "USD"),
        svc("onedrive", "OneDrive", Category.CLOUD, 0xFF0078D4, listOf("com.microsoft.skydrive"), listOf("onedrive"), 1.99, "USD"),
        svc("yandex_disk", "Yandex Disk", Category.CLOUD, 0xFF0066FF, listOf("ru.yandex.disk"), listOf("яндекс диск", "yandex disk", "yandex 360", "яндекс 360"), 149.0, "RUB"),
        svc("mailru_cloud", "Cloud Mail.ru", Category.CLOUD, 0xFF005FF9, listOf("ru.mail.cloud"), listOf("облако mail.ru", "cloud mail.ru", "облако"), 149.0, "RUB"),
        // News / reading
        svc("medium", "Medium", Category.NEWS, 0xFF121212, listOf("com.medium.reader"), listOf("medium.com"), 5.0, "USD"),
        svc("nyt", "New York Times", Category.NEWS, 0xFF000000, listOf("com.nytimes.android"), listOf("nytimes", "new york times"), 4.0, "USD"),
        svc("kindle_unlimited", "Kindle Unlimited", Category.READING, 0xFFFF9900, listOf("com.amazon.kindle"), listOf("kindle unlimited", "kindle"), 11.99, "USD"),
        svc("audible", "Audible", Category.READING, 0xFFF8991C, listOf("com.audible.application"), listOf("audible"), 14.95, "USD"),
        // VPN
        svc("nordvpn", "NordVPN", Category.VPN, 0xFF4687FF, listOf("com.nordvpn.android"), listOf("nordvpn", "nord vpn", "нордвпн"), 12.99, "USD"),
        svc("expressvpn", "ExpressVPN", Category.VPN, 0xFFDA3940, listOf("com.expressvpn.vpn"), listOf("expressvpn", "express vpn"), 12.95, "USD"),
        svc("proton", "Proton", Category.VPN, 0xFF6D4AFF, listOf("ch.protonvpn.android"), listOf("proton", "protonvpn", "protonmail", "протон"), 9.99, "USD"),
        // Fitness
        svc("strava", "Strava", Category.FITNESS, 0xFFFC4C02, listOf("com.strava"), listOf("strava"), 11.99, "USD"),
        svc("headspace", "Headspace", Category.FITNESS, 0xFFF47D31, listOf("com.getsomeheadspace.android"), listOf("headspace"), 12.99, "USD"),
        svc("sberzdorovye", "Sber Health", Category.FITNESS, 0xFF21A038, emptyList(), listOf("сбер здоровье", "сберздоровье"), 299.0, "RUB"),
        // Mobile
        svc("mobile_operator", "Mobile plan", Category.MOBILE, 0xFF607D8B, emptyList(), listOf("мобильная связь", "тариф", "beeline", "билайн", "мегафон", "megafon", "tele2", "теле2"), 500.0, "RUB"),
    )

    private val byKeyMap: Map<String, KnownService> = all.associateBy { it.key }
    private val byPackageMap: Map<String, KnownService> =
        all.flatMap { s -> s.packageNames.map { it to s } }.toMap()

    fun byKey(key: String?): KnownService? = key?.let { byKeyMap[it] }

    fun byPackage(packageName: String): KnownService? = byPackageMap[packageName]

    fun search(query: String): List<KnownService> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all
        return all.filter { s -> s.name.lowercase().contains(q) || s.keywords.any { it.contains(q) } }
    }

    /** Longest keyword found in [text] at a word-ish boundary. */
    fun matchText(text: String): KnownService? {
        val t = text.lowercase()
        var best: Pair<KnownService, Int>? = null
        for (s in all) for (kw in s.keywords) {
            if (kw.length < 3 || (best != null && kw.length <= best.second)) continue
            if (containsWord(t, kw)) best = s to kw.length
        }
        return best?.first
    }

    private fun containsWord(text: String, kw: String): Boolean {
        var from = 0
        while (true) {
            val i = text.indexOf(kw, from)
            if (i < 0) return false
            val before = if (i == 0) ' ' else text[i - 1]
            val after = if (i + kw.length >= text.length) ' ' else text[i + kw.length]
            val startOk = !before.isLetterOrDigit() || !kw.first().isLetterOrDigit()
            val endOk = !after.isLetterOrDigit() || !kw.last().isLetterOrDigit()
            if (startOk && endOk) return true
            from = i + 1
        }
    }
}

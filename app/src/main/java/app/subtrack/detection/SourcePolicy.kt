package app.subtrack.detection

import kotlinx.serialization.Serializable

/**
 * The stored state of one app. [auto] = added by itself after a message that looked like a bank operation, at
 * [addedAt]; false once the user added or switched it.
 */
@Serializable
data class SourceChoice(val on: Boolean, val auto: Boolean = false, val addedAt: Long = 0)

/** Pure decisions about sources (unit tested). The user's choice always wins. */
object SourcePolicy {

    enum class Action { RECORD, AUTO_ADD, SKIP }

    /**
     * @param choice the stored state of the package, null when it was never added or switched
     * @param knownBank a bank / wallet from the built-in list, or the default SMS app
     * @param eligible an unknown app that may be a bank at all (not a messenger, browser, shop ...)
     */
    fun action(choice: SourceChoice?, knownBank: Boolean, eligible: Boolean): Action = when {
        choice != null -> if (choice.on) Action.RECORD else Action.SKIP
        knownBank -> Action.RECORD
        eligible -> Action.AUTO_ADD
        else -> Action.SKIP
    }

    private val DENIED_PREFIXES = listOf(
        "android", "com.android.", "com.google.android.", "com.samsung.android.", "com.miui.", "com.huawei.",
        // messengers
        "org.telegram", "org.thunderdog.challegram", "com.whatsapp", "com.viber", "org.thoughtcrime.securesms",
        "com.discord", "com.vkontakte", "com.vk.", "ru.oneme.app", "com.skype", "jp.naver.line", "com.tencent.",
        "com.kakao", "com.snapchat", "com.imo.", "com.icq", "ru.mail.", "im.vector", "ch.threema", "com.Slack",
        "com.microsoft.teams", "us.zoom",
        // mail and browsers
        "ru.yandex.mail", "com.yahoo.", "com.microsoft.office", "ch.protonmail", "ch.protonvpn",
        "org.mozilla", "com.opera", "com.yandex.browser", "ru.yandex.searchplugin", "com.microsoft.emmx",
        "com.brave", "com.duckduckgo", "com.UCMobile",
        // social
        "com.facebook", "com.instagram", "com.zhiliaoapp", "com.ss.android", "com.twitter", "ru.ok.", "com.reddit",
        "com.pinterest", "com.linkedin", "com.tinder",
        // shops and classifieds
        "com.amazon.", "com.alibaba", "ru.aliexpress", "com.ebay", "com.avito", "ru.avito", "ru.lamoda",
        "ru.market", "ru.megamarket", "kz.slando", "com.shein", "com.einnovation.temu", "com.olx",
        // delivery and taxi
        "ru.yandex.taxi", "com.yandex.lavka", "com.ubercab", "ee.mtakso", "sinet.startup.inDriver",
        "com.citymobil", "ru.foodfox", "com.deliveryclub", "com.glovo", "com.wolt", "ru.sbcs.store",
        "kz.chocofood", "ru.dodopizza", "com.yandex.eda", "ru.instamart", "com.taximaxim",
        // work trackers
        "com.atlassian", "com.asana", "com.trello", "com.github", "ru.yandex.tracker", "com.bitrix24",
    )

    /** Words in a package name that mark an app which is never a bank. */
    private val DENIED_WORDS = listOf(
        "taxi", "delivery", "messenger", "messaging", "browser", "chat", "shop", "marketplace", "food", "game",
    )

    fun isDenied(packageName: String): Boolean {
        if (packageName == "android") return true
        val lower = packageName.lowercase()
        return DENIED_PREFIXES.any { it != "android" && packageName.startsWith(it) } ||
            DENIED_WORDS.any { it in lower }
    }
}

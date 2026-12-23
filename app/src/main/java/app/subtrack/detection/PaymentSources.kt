package app.subtrack.detection

/** Package-name prefixes of banks, wallets, stores and SMS apps whose notifications are worth parsing. */
object PaymentSources {
    private val PREFIXES = listOf(
        // RU banks / wallets
        "ru.sberbankmobile", "ru.sberbank", "com.idamob.tinkoff", "ru.tinkoff", "ru.tbank",
        "ru.alfabank", "ru.vtb24", "ru.vtb", "ru.ozon.app.android", "ru.ozon.", "com.yandex.bank",
        "ru.yandex.bank", "ru.raiffeisen", "ru.raiffeisennews", "ru.mts.bank", "ru.mts.money",
        "ru.gazprombank", "ru.psbank", "ru.pochta.bank", "ru.sovcombank", "ru.openbank", "ru.akbars",
        "ru.rshb", "ru.mkb", "ru.yoomoney", "ru.yandex.money", "ru.cardsmobile", "com.wildberries.ru",
        "ru.sbermarket", "ru.beeline", "ru.megafon", "ru.tele2",
        "ru.sovcomcard", "ru.halvacard", "com.bspb", "ru.bspb", "ru.uralsib", "ru.rosbank", "ru.otpbank",
        "ru.unicreditbank", "ru.homecredit", "ru.dvbank", "ru.tochka", "com.tochka", "ru.modulbank",
        "ru.nspk", "ru.domrfbank", "ru.centrinvest", "ru.rncb", "ru.avangard", "ru.mtsbank",
        // KZ / BY / UA / UZ / KG
        "kz.kaspi", "com.kaspi", "kz.halykbank", "kz.jusan", "kz.forte", "kz.bcc", "kz.eurasian",
        "by.belinvestbank", "by.priorbank", "by.alfabank", "ua.privatbank", "ua.monobank", "kg.optima",
        // Global wallets / stores / mail / SMS
        "com.google.android.apps.walletnfcrel", "com.google.android.apps.nbu.paisa.user",
        "com.android.vending", "com.google.android.gm",
        "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms",
        "com.android.messaging", "com.samsung.android.spay", "com.paypal", "com.revolut",
        "com.wise", "com.monzo", "com.n26", "com.amazon.mShop", "com.apple.android.music",
    )

    /** Whitelisted sources that are not card statements (store receipts, mail): subscriptions only, no spending. */
    private val NOT_A_BANK = listOf(
        "com.android.vending", "com.google.android.gm", "com.amazon.mShop", "com.apple.android.music",
    )

    fun isWhitelisted(packageName: String): Boolean = PREFIXES.any { packageName.startsWith(it) }

    /**
     * Sources whose notifications may become transactions. Unknown packages (messengers, mail, browsers)
     * never do, so a chat line like "перевод 500р" is not recorded as spending.
     */
    fun isTransactionSource(packageName: String): Boolean =
        isWhitelisted(packageName) && NOT_A_BANK.none { packageName.startsWith(it) }
}

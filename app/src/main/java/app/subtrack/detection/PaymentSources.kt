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

    /** Exact package ids checked against their Google Play listing (1.1.0). Each is also in the manifest queries. */
    val VERIFIED = setOf(
        // KZ
        "kz.tsb.app24", "kz.kkb.homebank", "kz.halyk.onlinebank", "kz.forte.bank", "kz.bcc.starbanking",
        "ffinbank.MyFreedom", "kz.sdk.hcsbk.otbasy_mobile", "kz.berekebank.mobile.app", "kz.eubank.smartbank",
        "kz.home.capp", "kz.rbk.individual", "kz.altyn.portalmobile", "kz.nurbank.app", "kz.bnk.app",
        // KG
        "com.maanavan.mb_kyrgyzstan", "kg.bta.mobilebank2", "kg.optima.mobile.compose.efr.prod",
        "kz.optimabank.optima24",
        // UZ
        "air.com.ssdsoftwaresolutions.clickuz", "uz.dida.payme", "uz.kapitalbank.android", "uz.hamkorbank.mobile",
        "ge.space.app.uzbekistan",
        // BY
        "by.softclub.belarusbank", "com.mobicon.mbank2.belarusbank", "by.st.priormobile",
        // AZ / AM / GE
        "az.kapitalbank.mbanking", "iba.mobilbank", "am.ameriabank.online.MobileBank", "com.banqr.ameriabank",
        "ge.bog.mobilebank", "com.icomvision.bsc.tbc",
        // TR
        "com.garanti.cepsubesi", "com.pozitron.iscep", "com.akbank.android.apps.akbank_direkt", "com.ykb.android",
        "com.ziraat.ziraatmobil",
        // UA
        "com.ftband.mono", "ua.raiffeisen.myraif", "com.fuib.android.spot.online", "ua.oschadbank.flumo",
        "ua.alfabank.mobile.android", "ua.otpbank.android",
    )

    private val WALLETS = listOf(
        "com.google.android.apps.walletnfcrel", "com.google.android.apps.nbu.paisa.user", "com.samsung.android.spay",
        "ru.cardsmobile", "ru.yoomoney", "ru.yandex.money", "com.paypal",
    )

    /** Whitelisted sources that are not card statements (store receipts, mail): subscriptions only, no spending. */
    private val NOT_A_BANK = listOf(
        "com.android.vending", "com.google.android.gm", "com.amazon.mShop", "com.apple.android.music",
    )

    /** SMS apps: bank SMS arrive here, but so do chats. */
    private val SMS_APPS = listOf(
        "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms", "com.android.messaging",
    )

    /** Whitelisted shops and mobile operators: their "amount + name" texts are usually offers, a verb is required. */
    private val VERB_REQUIRED = listOf(
        "com.wildberries.ru", "ru.ozon.app.android", "ru.sbermarket", "ru.beeline", "ru.megafon", "ru.tele2",
    )

    fun isWhitelisted(packageName: String): Boolean =
        packageName in VERIFIED || PREFIXES.any { packageName.startsWith(it) }

    /**
     * Sources whose notifications become transactions without asking. Unknown packages only do after the user says
     * yes (see [SourcePolicy]).
     */
    fun isTransactionSource(packageName: String): Boolean =
        isWhitelisted(packageName) && NOT_A_BANK.none { packageName.startsWith(it) }

    /** Store / mail: whitelisted for subscription detection only. */
    fun isNotABank(packageName: String): Boolean = NOT_A_BANK.any { packageName.startsWith(it) }

    fun isSmsApp(packageName: String): Boolean = SMS_APPS.any { packageName.startsWith(it) }

    fun isWallet(packageName: String): Boolean = WALLETS.any { packageName.startsWith(it) }

    /** Which of two reports of one operation describes it better: bank app, then SMS, then wallet. */
    fun detailRank(packageName: String): Int = when {
        isWallet(packageName) -> 0
        isSmsApp(packageName) -> 1
        else -> 2
    }

    /** May a message of just "amount + merchant" (no verb) from this transaction source be recorded? */
    fun allowsBare(packageName: String): Boolean =
        !isSmsApp(packageName) && !isNotABank(packageName) && VERB_REQUIRED.none { packageName.startsWith(it) }
}

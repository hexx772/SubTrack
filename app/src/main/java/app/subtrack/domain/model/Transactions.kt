package app.subtrack.domain.model

enum class TxType { EXPENSE, INCOME }

enum class TxSource { NOTIFICATION, MANUAL, SHARED_TEXT }

/** Where the amount of a transaction came from (v4). */
enum class AmountSource { PARSED, BALANCE, RULE, MANUAL }

/** AMOUNT: "remember the amount of an amount-less charge"; IGNORE: "this notification is not an operation". */
enum class RuleKind { AMOUNT, IGNORE }

/** Expense + income kinds; icon/label live in ui/components/SpendCategoryUi.kt. */
enum class SpendCategory {
    GROCERIES, CAFES, TRANSPORT, TAXI, FUEL, SHOPPING, MARKETPLACES, HEALTH, BEAUTY, ENTERTAINMENT,
    SUBSCRIPTIONS, MOBILE_INTERNET, UTILITIES, TRAVEL, EDUCATION, PETS, HOME, GIFTS, TRANSFERS, CASH, FEES, OTHER,

    // income
    SALARY, INCOME_TRANSFER, CASHBACK, REFUND, INCOME_OTHER,
}

data class Transaction(
    val id: Long = 0,
    val type: TxType,
    val amount: Double,                 // always positive
    val currency: String,               // ISO-4217
    val merchant: String,               // cleaned display name
    val category: SpendCategory,
    val timestamp: Long,                // epoch millis of the operation (notification post time)
    val note: String = "",
    val source: TxSource,
    val sourceApp: String = "",         // package of the bank app
    val subscriptionId: Long? = null,   // linked tracked subscription, if matched
    val rawHash: String? = null,        // sha-256 of normalized raw text + minute bucket; dedupe key (raw text NOT stored)
    val needsAmount: Boolean = false,   // amount unknown (0.0); the user can fill it in later
    val sourceChannel: String? = null,  // v4: notification channel id of the source notification (no text)
    val shapeHash: String? = null,      // v4: hash of the normalized "shape" of the notification (no text)
    val amountSource: AmountSource = AmountSource.PARSED, // v4
)

/**
 * v4 user-taught rule. Only normalized keys and a short human [label] are stored, never raw notification text.
 * AMOUNT rules: [merchantKey] + [sourcePackage] -> [amount]; IGNORE rules: [sourcePackage] + [channelId] + [shapeHash].
 */
data class AmountRule(
    val id: Long = 0,
    val kind: RuleKind,
    val merchantKey: String,
    val sourcePackage: String,
    val channelId: String? = null,
    val shapeHash: String? = null,
    val label: String,
    val amount: Double? = null,
    val currency: String? = null,
    val category: SpendCategory? = null,
    val createdAt: Long = 0,
    val useCount: Int = 0,
)

# SubTrack — Architecture

Android subscription tracker. Material 3 (dynamic color), multi-currency with conversion to a
user-chosen base currency, automatic subscription detection, Material 3 home-screen widgets.

This document describes the architecture of the app. It was originally written as the **contract**
between the agents building the app in parallel: signatures listed here are fixed, and each agent
owned only the files listed for it.

## Toolchain / versions (do not change)

| Item | Value |
|---|---|
| JDK | 17 (`C:\Program Files\Microsoft\jdk-17*`) — set `JAVA_HOME` before running Gradle |
| Android SDK | `%LOCALAPPDATA%\Android\Sdk` (platform 35, build-tools 35.0.0) |
| Gradle | 8.11.1 (wrapper) |
| AGP | 8.7.3 |
| Kotlin | 2.1.0 (+ `org.jetbrains.kotlin.plugin.compose` 2.1.0, `plugin.serialization` 2.1.0) |
| KSP | 2.1.0-1.0.29 |
| Compose BOM | 2024.12.01 (material3 1.3.1, material-icons-extended, material3-adaptive-navigation-suite) |
| activity-compose | 1.9.3 |
| lifecycle (runtime-compose, viewmodel-compose) | 2.8.7 |
| navigation-compose | 2.8.5 (type-safe routes, kotlinx.serialization) |
| kotlinx-serialization-json | 1.7.3 |
| coroutines | 1.9.0 |
| Room | 2.6.1 (ksp) |
| DataStore preferences | 1.1.1 |
| WorkManager | 2.10.0 |
| Glance (appwidget + material3) | 1.2.0 |
| core-ktx | 1.15.0 |
| core-splashscreen | 1.0.1 |
| minSdk / targetSdk / compileSdk | 26 / 35 / 35 |

No Hilt; manual DI through `AppContainer`. No chart library: charts are drawn with Compose `Canvas`.
No networking library: `HttpURLConnection` + kotlinx.serialization.

Single module `:app`, package / applicationId **`app.subtrack`**.

## Package layout

```
app.subtrack
├── SubTrackApp.kt                 Application; holds AppContainer; calls WorkScheduler.scheduleAll
├── AppContainer.kt                manual DI
├── MainActivity.kt                edge-to-edge, theme, nav host, intent handling
├── data/db/…                      Room: entities, DAOs, AppDatabase, Converters
├── data/repo/…                    SubscriptionRepository, DetectedChargeRepository, RatesRepository, SettingsRepository
├── data/rates/…                   RatesApi (network), DefaultRates (assets/default_rates.json)
├── domain/model/…                 pure Kotlin models
├── domain/…                       BillingCalculator, CurrencyConverter, SummaryCalculator, MoneyFormatter, Currencies
├── domain/catalog/ServiceCatalog.kt  known services (name, brand color, category, packages, keywords, default price)
├── detection/…                    ChargeParser, PaymentNotificationListener, InstalledAppsScanner, ShareIntentHandler, DetectionController
├── work/…                         RatesRefreshWorker, ReminderWorker, WorkScheduler, NotificationHelper
├── widget/…                       Glance widgets, receivers, WidgetUpdater
└── ui/
    ├── theme/                     Color, Theme (SubTrackTheme), Type, Shapes
    ├── navigation/                Routes, AppNavHost (NavigationSuiteScaffold)
    ├── components/                shared composables
    ├── home/  subscriptions/  detail/  stats/            (browse agent)
    └── edit/  settings/  detected/  onboarding/          (edit agent)
```

## Domain models (`app.subtrack.domain.model`)

```kotlin
enum class PeriodUnit { DAY, WEEK, MONTH, YEAR }
data class BillingCycle(val count: Int = 1, val unit: PeriodUnit = PeriodUnit.MONTH)

enum class Category { VIDEO, MUSIC, GAMING, AI, SOFTWARE, CLOUD, NEWS, READING, FITNESS, EDUCATION, SHOPPING, MOBILE, VPN, OTHER }
enum class SubscriptionStatus { ACTIVE, PAUSED, CANCELLED }
enum class SubscriptionSource { MANUAL, NOTIFICATION, INSTALLED_APP, SHARED_TEXT }

data class Subscription(
    val id: Long = 0,
    val name: String,
    val serviceKey: String? = null,       // ServiceCatalog key, null for custom
    val price: Double,
    val currency: String,                  // ISO-4217
    val cycle: BillingCycle = BillingCycle(),
    val startDate: LocalDate,              // first (anchor) payment date
    val category: Category = Category.OTHER,
    val color: Int,                        // ARGB brand color
    val status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
    val isTrial: Boolean = false,
    val trialEndDate: LocalDate? = null,
    val remindDaysBefore: Int = 1,         // -1 = no reminder
    val paymentMethod: String = "",
    val url: String = "",
    val notes: String = "",
    val source: SubscriptionSource = SubscriptionSource.MANUAL,
    val createdAt: Long = System.currentTimeMillis(),
)

enum class DetectionKind { NOTIFICATION, INSTALLED_APP, SHARED_TEXT }
enum class DetectionStatus { PENDING, ACCEPTED, DISMISSED }
data class DetectedCharge(
    val id: Long = 0,
    val merchant: String,                  // display name (service name or raw merchant)
    val serviceKey: String? = null,
    val amount: Double? = null,
    val currency: String? = null,
    val detectedAt: Long = System.currentTimeMillis(),
    val sourceApp: String = "",            // package name of notifying app / scanned app
    val rawText: String = "",
    val kind: DetectionKind,
    val status: DetectionStatus = DetectionStatus.PENDING,
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }
data class AppSettings(
    val baseCurrency: String = "USD",       // repository default = Currencies.defaultForLocale()
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val remindersEnabled: Boolean = true,
    val defaultReminderDays: Int = 1,
    val notificationDetectionEnabled: Boolean = false,
    val onboardingDone: Boolean = false,
)

data class ExchangeRates(
    val base: String = "USD",
    val rates: Map<String, Double>,         // units of currency per 1 USD; contains "USD" -> 1.0
    val updatedAt: Long,                    // epoch millis, 0 = bundled defaults
)
```

## Domain logic (`app.subtrack.domain`)

```kotlin
object BillingCalculator {
    /** Payment dates are startDate + k*cycle computed FROM startDate (no day drift: Jan 31 -> Feb 28 -> Mar 31).
     *  If isTrial && trialEndDate != null && trialEndDate >= today -> returns trialEndDate. */
    fun nextPaymentDate(sub: Subscription, today: LocalDate = LocalDate.now()): LocalDate
    fun paymentsBetween(sub: Subscription, from: LocalDate, to: LocalDate): List<LocalDate>   // inclusive, ACTIVE only (else empty)
    fun monthlyCost(price: Double, cycle: BillingCycle): Double   // DAY*30.436875, WEEK*4.348125, MONTH /count, YEAR /(12*count)
    fun yearlyCost(price: Double, cycle: BillingCycle): Double
    fun daysUntil(date: LocalDate, today: LocalDate = LocalDate.now()): Long
}

class CurrencyConverter(val rates: ExchangeRates) {
    fun convert(amount: Double, from: String, to: String): Double?   // null if either code unknown
    fun canConvert(code: String): Boolean
}

data class CurrencyInfo(val code: String, val name: String, val symbol: String, val flag: String)
object Currencies {
    val popular: List<String>                  // RUB, USD, EUR, KZT, BYN, UAH, GBP, TRY, CNY, JPY, INR, AED, GEL, AMD, UZS, KGS, PLN, CHF, CAD, AUD, BRL, KRW
    fun all(): List<CurrencyInfo>              // every code present in bundled rates, sorted, localized names via java.util.Currency
    fun info(code: String): CurrencyInfo
    fun flagFor(code: String): String          // "EUR" -> 🇪🇺, "USD" -> 🇺🇸 (regional indicators from first 2 letters), fallback "💱"
    fun defaultForLocale(locale: Locale = Locale.getDefault()): String
}

object MoneyFormatter {
    fun format(amount: Double, currency: String, locale: Locale = Locale.getDefault()): String   // "1 299,00 ₽", "$9.99"; fraction digits = Currency.defaultFractionDigits
    fun formatCompact(amount: Double, currency: String, locale: Locale = Locale.getDefault()): String  // no fraction digits when amount >= 1000
}

data class SubscriptionItem(
    val sub: Subscription,
    val nextPayment: LocalDate,
    val daysLeft: Long,
    val priceInBase: Double?,      // null if not convertible
    val monthlyInBase: Double?,
)
data class Summary(
    val baseCurrency: String,
    val monthlyTotal: Double,      // ACTIVE subs only, converted
    val yearlyTotal: Double,
    val activeCount: Int,
    val items: List<SubscriptionItem>,          // ALL subs, sorted: active by nextPayment, then paused, then cancelled
    val upcoming: List<SubscriptionItem>,       // active, nextPayment within 30 days, sorted asc
    val byCategory: List<Pair<Category, Double>>, // monthly in base, desc
    val unconvertibleCurrencies: Set<String>,
)
object SummaryCalculator {
    fun build(subs: List<Subscription>, rates: ExchangeRates, baseCurrency: String, today: LocalDate = LocalDate.now()): Summary
}
```

### Service catalog (`app.subtrack.domain.catalog`)

```kotlin
data class KnownService(
    val key: String, val name: String, val category: Category, val color: Long,   // 0xFFRRGGBB
    val packageNames: List<String> = emptyList(), val keywords: List<String> = emptyList(),  // lowercase, incl. Russian spellings
    val defaultPrice: Double? = null, val defaultCurrency: String? = null,
    val defaultCycle: BillingCycle = BillingCycle(), val url: String = "", val manageUrl: String = "",
)
object ServiceCatalog {
    val all: List<KnownService>                       // ~70 services: global + RU/CIS (Yandex Plus, Kinopoisk, VK Music, Okko, ivi, Start, Wink, Premier, Kion, Litres, Сбер Прайм, Ozon Premium, Telegram Premium, ...)
    fun byKey(key: String?): KnownService?
    fun byPackage(packageName: String): KnownService?
    fun search(query: String): List<KnownService>     // name/keywords contains, case-insensitive
    fun matchText(text: String): KnownService?        // longest keyword found in text (word-ish match)
}
```
Brand **logos are not bundled** (trademarks). Services are shown with a colored letter avatar (`ServiceAvatar`).

## Data layer

`AppContainer(context)` exposes:
```kotlin
val subscriptionRepository: SubscriptionRepository
val detectedChargeRepository: DetectedChargeRepository
val ratesRepository: RatesRepository
val settingsRepository: SettingsRepository
```
Access: `val Context.appContainer: AppContainer` (extension in `AppContainer.kt`, via `applicationContext as SubTrackApp`).

```kotlin
class SubscriptionRepository {
    fun observeAll(): Flow<List<Subscription>>
    fun observe(id: Long): Flow<Subscription?>
    suspend fun get(id: Long): Subscription?
    suspend fun getAll(): List<Subscription>
    suspend fun upsert(sub: Subscription): Long          // returns id; calls WidgetUpdater.requestUpdate(context)
    suspend fun delete(id: Long)                         // calls WidgetUpdater.requestUpdate
    suspend fun setStatus(id: Long, status: SubscriptionStatus)  // calls WidgetUpdater.requestUpdate
}
class DetectedChargeRepository {
    fun observePending(): Flow<List<DetectedCharge>>
    fun observePendingCount(): Flow<Int>
    suspend fun get(id: Long): DetectedCharge?
    suspend fun add(charge: DetectedCharge): Long?       // null if duplicate (same serviceKey-or-merchant, PENDING or DISMISSED, within 25 days; INSTALLED_APP: same serviceKey ever)
    suspend fun setStatus(id: Long, status: DetectionStatus)
}
class RatesRepository {
    fun observeRates(): Flow<ExchangeRates>              // falls back to bundled assets/default_rates.json
    suspend fun current(): ExchangeRates
    suspend fun refresh(): Result<ExchangeRates>         // RatesApi: open.er-api.com/v6/latest/USD, fallback cdn.jsdelivr.net fawazahmed0 currency-api
}
class SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun current(): AppSettings
    suspend fun setBaseCurrency(code: String); suspend fun setThemeMode(mode: ThemeMode); suspend fun setDynamicColor(enabled: Boolean)
    suspend fun setRemindersEnabled(enabled: Boolean); suspend fun setDefaultReminderDays(days: Int)
    suspend fun setNotificationDetectionEnabled(enabled: Boolean); suspend fun setOnboardingDone(done: Boolean)
}
```

## Cross-agent entry points (foundation creates stubs, owners fill them in)

```kotlin
// widget/WidgetUpdater.kt  (owner: widgets agent)
object WidgetUpdater { fun requestUpdate(context: Context) }

// detection/DetectionController.kt  (owner: detection agent)
object DetectionController {
    fun isNotificationAccessGranted(context: Context): Boolean
    fun openNotificationAccessSettings(context: Context)
    suspend fun scanInstalledApps(context: Context): Int          // returns number of new suggestions
}
// detection/ShareIntentHandler.kt  (owner: detection agent)
object ShareIntentHandler { suspend fun handle(context: Context, intent: Intent): Long? }   // ACTION_SEND text/plain -> DetectedCharge id

// work/WorkScheduler.kt  (owner: detection agent)
object WorkScheduler {
    fun scheduleAll(context: Context)       // periodic rates refresh (12h, network), daily reminder worker
    fun refreshRatesNow(context: Context)   // one-time expedited rates refresh
}
// work/NotificationHelper.kt (owner: detection agent)
object NotificationHelper { fun ensureChannels(context: Context) }
```

### Screens (foundation creates stub composables, owners replace bodies; signatures fixed)

```kotlin
// browse agent
fun HomeScreen(onOpenSubscription: (Long) -> Unit, onAdd: () -> Unit, onOpenDetected: () -> Unit, onOpenStats: () -> Unit)
fun SubscriptionsScreen(onOpenSubscription: (Long) -> Unit, onAdd: () -> Unit)
fun StatsScreen(onOpenSubscription: (Long) -> Unit)
fun SubscriptionDetailScreen(id: Long, onBack: () -> Unit, onEdit: (Long) -> Unit)
// edit agent
fun EditSubscriptionScreen(id: Long, detectedId: Long, serviceKey: String?, onBack: () -> Unit, onSaved: (Long) -> Unit)
fun SettingsScreen(onOpenDetected: () -> Unit)
fun DetectedScreen(onBack: () -> Unit, onAccept: (detectedId: Long) -> Unit)
fun OnboardingScreen(onDone: () -> Unit)
```

Routes (`ui/navigation/Routes.kt`, kotlinx.serialization):
`HomeRoute`, `SubscriptionsRoute`, `StatsRoute`, `SettingsRoute` (top-level, shown in NavigationSuiteScaffold),
`DetailRoute(id: Long)`, `EditRoute(id: Long = 0, detectedId: Long = 0, serviceKey: String? = null)`, `DetectedRoute`, `OnboardingRoute`.
Detail/Edit/Detected/Onboarding hide the navigation suite.

MainActivity intent extras: `EXTRA_SUBSCRIPTION_ID` (Long, from widgets -> DetailRoute), `EXTRA_OPEN_ADD` (Boolean -> EditRoute()),
`EXTRA_OPEN_DETECTED` (Boolean -> DetectedRoute), `ACTION_SEND` text -> `ShareIntentHandler.handle` -> `EditRoute(detectedId = id)`.
Constants live in `MainActivity.Companion`.

### Shared UI helpers (foundation, `ui/components`)

```kotlin
@Composable fun ServiceAvatar(name: String, color: Int, modifier: Modifier = Modifier, size: Dp = 44.dp)   // rounded-square, first letter, auto contrast text
@Composable fun Category.label(): String ; val Category.icon: ImageVector
@Composable fun cycleLabel(cycle: BillingCycle): String          // "monthly", "every 3 months", "yearly"…
@Composable fun daysLeftLabel(days: Long): String                // "today", "tomorrow", "in 5 days", "overdue"
fun formatDate(date: LocalDate, locale: Locale = Locale.getDefault()): String          // "12 Dec 2026" medium style
fun formatShortDate(date: LocalDate, locale: Locale = Locale.getDefault()): String     // "12 Dec"
@Composable inline fun <reified VM : ViewModel> appViewModel(key: String? = null, crossinline create: (AppContainer) -> VM): VM
@Composable fun EmptyState(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null)
```

## Resources / strings

Default `values/` = English, `values-ru/` = Russian. **Every agent has its own string file and name prefix** so
files never collide:

| Owner | File | Prefixes |
|---|---|---|
| foundation | `strings_common.xml` | `app_name`, `common_`, `category_`, `cycle_`, `nav_` |
| browse | `strings_browse.xml` | `home_`, `list_`, `detail_`, `stats_` |
| edit | `strings_edit.xml` | `edit_`, `settings_`, `detected_`, `onboarding_`, `currency_` |
| widgets | `strings_widgets.xml` | `widget_` |
| detection | `strings_detection.xml` | `detection_`, `notif_`, `work_` |

Plurals use `<plurals>` with Russian forms one/few/many/other.

The manifest, Gradle files, `res/xml/*widget_info*.xml` placeholders and all components declared in the
manifest are created by the foundation agent so parallel agents do not edit shared files. If an agent truly
needs a manifest/Gradle change it must say so in its final report instead of editing.

## Automatic detection (how subscriptions are found besides manual entry)

1. **Payment notification listener** (`NotificationListenerService`, opt-in, user grants Notification access):
   bank / wallet / Google Play notifications are parsed by `ChargeParser` (amount + currency + merchant,
   RU & EN formats: "Списание 299 ₽ YANDEX*PLUS", "Покупка 9,99 $ NETFLIX.COM", "You paid $9.99 to Spotify",
   "Google Play: подписка ... продлена"). Matches against `ServiceCatalog.matchText` or recurring keywords
   ("подписка", "subscription", "renew", "продлен"). Results go to the **Detected inbox** (never auto-added).
   Raw text stays on-device.
2. **Installed apps scan**: `<queries>` with catalog package names; installed subscription apps become suggestions.
3. **Share-to-app**: share a receipt email / SMS / bank push text into SubTrack -> parsed -> prefilled form.
4. **Recurring-charge heuristic**: a merchant charged with a similar amount ~monthly is flagged as a likely subscription.
Not used: READ_SMS (Play policy), Gmail API (restricted scope) — documented as future options.

---

# v1.1: any bank (notification sources)

- `<queries>` has a MAIN/LAUNCHER intent, so every launchable app's notifications reach the listener.
- `PaymentSources` = built-in banks / wallets / SMS (plus the default SMS app). `SourcePolicy`: a stored
  `SourceChoice` always wins; a known bank records; an unknown app may add itself (`SourceApps.mayBeBank`,
  deny list) only when `MessageChecks.looksLikeBankOperation` (operation + amount + card or balance).
- Choices are JSON in the settings DataStore (`SourceRepository`); no Room schema change (still v5).
- `ChargeParser.parseBare`: "amount + merchant" without a verb, only for trusted bank / wallet apps.
- `DetectedInserter` + `ReportLedger`: one record per operation when bank and wallet both report it; a record
  takes one report per source; different notification keys from one source are different operations.
- `DiagnosticsStore`: opt-in file in `noBackupFilesDir` (20 entries, 7 days). `SampleMask` before sharing.

---

# v2: Spending tracking (Траты)

Adds automatic tracking of every bank card **expense** (and optionally **income**) parsed from bank / wallet / SMS
notifications, a manual add/edit flow and a new **«Траты»** tab. **All existing functionality stays** (subscriptions,
subscription auto-detection inbox, reminders, widgets, currencies). Subscription detection keeps working exactly as
before; a bank charge for a known subscription is recorded as a transaction too (category SUBSCRIPTIONS) *and* still
goes to the Detected inbox if it isn't tracked yet.

## Domain (`app.subtrack.domain.model`, new file `Transactions.kt`)

```kotlin
enum class TxType { EXPENSE, INCOME }
enum class TxSource { NOTIFICATION, MANUAL, SHARED_TEXT }
enum class SpendCategory {           // expenses + income kinds; icon/label in ui/components/SpendCategoryUi.kt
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
    val merchant: String,               // cleaned display name ("Пятёрочка", "Яндекс Такси", "Перевод от Ивана И.")
    val category: SpendCategory,
    val timestamp: Long,                // epoch millis of the operation (notification post time)
    val note: String = "",
    val source: TxSource,
    val sourceApp: String = "",         // package of the bank app
    val subscriptionId: Long? = null,   // linked tracked subscription, if matched
    val rawHash: String? = null,        // sha-256 of normalized raw text + minute bucket; dedupe key (raw text NOT stored)
)
```
`AppSettings` gains: `trackExpenses: Boolean = true`, `trackIncome: Boolean = true`, `spendingTrackingEnabled: Boolean = true`
(master switch for auto-recording; still needs notification access). SettingsRepository gets matching setters
`setTrackExpenses`, `setTrackIncome`, `setSpendingTrackingEnabled`.

```kotlin
object SpendCategorizer {             // domain/SpendCategorizer.kt — pure Kotlin, unit-tested
    fun categorize(merchant: String, rawText: String, type: TxType, isKnownSubscription: Boolean): SpendCategory
}   // keyword tables RU+EN (пятерочка/магнит/перекресток/вкусвилл/лента/ашан → GROCERIES; кофе/кафе/ресторан/
    // макдоналдс/вкусно и точка/kfc/бургер → CAFES; метро/мосгортранс/тройка → TRANSPORT; яндекс такси/uber/ситимобил → TAXI;
    // азс/лукойл/газпромнефть/роснефть/shell → FUEL; ozon/wildberries/wb/яндекс маркет/aliexpress/мегамаркет → MARKETPLACES;
    // аптека/клиника → HEALTH; мтс/билайн/мегафон/теле2/ростелеком → MOBILE_INTERNET; жкх/мосэнергосбыт → UTILITIES;
    // перевод → TRANSFERS (expense) / INCOME_TRANSFER (income); зарплата/аванс → SALARY; кэшбэк/cashback → CASHBACK;
    // возврат/refund → REFUND; снятие наличных/atm/банкомат → CASH; комиссия → FEES; ...)

data class MonthSpending(
    val month: YearMonth, val baseCurrency: String,
    val expenseTotal: Double, val incomeTotal: Double,           // converted to base; income 0 if trackIncome == false
    val byCategory: List<Pair<SpendCategory, Double>>,           // expenses only, desc
    val byDay: List<Pair<LocalDate, Double>>,                    // expenses per day of month (all days, 0-filled)
    val topMerchants: List<Pair<String, Double>>,                // expenses, top 5
    val unconvertibleCurrencies: Set<String>,
)
object SpendingCalculator {           // domain/SpendingCalculator.kt
    fun month(txs: List<Transaction>, month: YearMonth, rates: ExchangeRates, baseCurrency: String, zone: ZoneId = ZoneId.systemDefault()): MonthSpending
}
```

## Data
Room **version 2** with a real `Migration(1, 2)` creating table `transactions` (indices on `timestamp`, `rawHash` unique-nullable,
`category`). Never `fallbackToDestructiveMigration` — users have real data. Export schema 2.

```kotlin
class TransactionRepository {        // data/repo/TransactionRepository.kt, exposed by AppContainer.transactionRepository
    fun observeMonth(month: YearMonth): Flow<List<Transaction>>          // desc by timestamp
    fun observeRange(fromMillis: Long, toMillis: Long): Flow<List<Transaction>>
    fun observeRecent(limit: Int): Flow<List<Transaction>>
    fun observe(id: Long): Flow<Transaction?>
    suspend fun get(id: Long): Transaction?
    suspend fun upsert(tx: Transaction): Long                           // calls WidgetUpdater.requestUpdate
    suspend fun insertDetected(tx: Transaction): Long?                  // null if rawHash already exists (dedupe)
    suspend fun delete(id: Long)
    suspend fun search(query: String): List<Transaction>
}
```

## Detection (`detection/`)
`ChargeParser` gets `fun parseTransaction(text: String, title: String? = null): ParsedTransaction?` returning
`ParsedTransaction(type: TxType, amount: Double, currency: String, merchant: String?, service: KnownService?)`:
EXPENSE for списание/покупка/оплата/платёж/перевод (outgoing)/снятие; INCOME for зачисление/пополнение/поступление/
перевод от/входящий перевод/зарплата/кэшбэк/возврат. Ignore OTP codes, declined/rejected operations ("отказ", "недостаточно
средств", "declined"), balance-only messages, ads. Existing `parse()` behaviour and tests remain unchanged.
`PaymentNotificationListener`: for each eligible notification → if `spendingTrackingEnabled` and type allowed by
`trackExpenses`/`trackIncome` → `transactionRepository.insertDetected(...)` (category via SpendCategorizer, link
`subscriptionId` when the merchant matches a tracked subscription). Then run the existing subscription-detection logic unchanged.
`ShareIntentHandler` unchanged (subscriptions), but shared text that parses as a transaction is NOT auto-added.

## UI
Top-level tabs (NavigationSuiteScaffold): **Главная, Траты, Подписки, Статистика, Настройки** (icons: Home, ReceiptLong,
Subscriptions, PieChart, Settings). New routes in `ui/navigation/Routes.kt`:
`SpendingRoute` (top-level), `TransactionRoute(id: Long)` (detail/edit), `AddTransactionRoute(type: String = "EXPENSE")`.
Entry points (fixed signatures):
```kotlin
fun SpendingScreen(onOpenTransaction: (Long) -> Unit, onAdd: (TxType) -> Unit)          // ui/spending/
fun TransactionScreen(id: Long, onBack: () -> Unit)                                     // ui/spending/  (view + edit + delete)
fun AddTransactionScreen(type: TxType, onBack: () -> Unit, onSaved: (Long) -> Unit)     // ui/spending/
```
- **Траты**: month switcher; hero "Потрачено за декабрь" (animated), income + balance row if trackIncome; segmented
  Расходы/Доходы/Все; category donut or horizontal bars; daily bar chart for the month; list grouped by day (sticky day headers
  with day total), rows: category icon in tonal circle, merchant, category · time, amount (expense "−1 250 ₽",
  income "+50 000 ₽" in tertiary/green tone), converted amount if foreign currency; search; FAB "Добавить" (expense/income).
  Empty state explaining auto-tracking with a button to Settings section (or hint text) when notification access is off.
- **Главная**: new card "Траты за месяц" (total, delta vs. last month, top 3 categories, last 3 transactions) + existing content.
- **Статистика**: segmented Подписки / Траты at top; Траты shows 6-month expense trend bars, categories, top merchants.
- **Настройки**: new section «Траты»: auto-recording switch, "Учитывать расходы", "Учитывать доходы" switches
  (default both on), link to notification access status.
Strings: `strings_spending.xml` (prefix `spend_`) + Russian; reuse M3 motion helpers in `ui/theme/Motion.kt`.

---

# v3: Transactions without an amount

`Transaction` gains `val needsAmount: Boolean = false`. When the bank notification has no amount and none can be
derived, the transaction is stored with `amount = 0.0`, `needsAmount = true` (currency = base currency or the card's last
known currency). All sums/aggregates naturally ignore it (amount 0); UIs show such rows as "Сумма не указана" and offer
to fill it. Room **version 3**, `Migration(2,3)`: `ALTER TABLE transactions ADD COLUMN needsAmount INTEGER NOT NULL DEFAULT 0`.
`TransactionRepository` adds: `fun observeNeedsAmount(): Flow<List<Transaction>>`, `fun observeNeedsAmountCount(): Flow<Int>`,
`suspend fun setAmount(id: Long, amount: Double, currency: String)` (clears needsAmount, refreshes widgets).

Amount recovery order in the listener (`detection/`):
1. Per-field parsing: try title, text, bigText, each textLine, each MessagingStyle message separately (latest first);
   don't only concatenate.
2. Notification updates: an amount-less transaction keyed by the notification key (`sbn.key`) is kept "pending" for
   3 minutes; if the same notification is re-posted (updated) with an amount, the existing row is updated instead of
   inserting a new one.
3. Balance delta: per card/account (key = package + card mask like "*1234" if present, else package), remember the last
   "Баланс/Доступно/Остаток/Available" value + currency + time (private SharedPreferences, no raw text). If a new
   notification has a balance but no amount and the previous balance for the same key is ≤ 30 days old, amount =
   |previous − new|, type = EXPENSE if it decreased, INCOME if it increased (respect trackIncome). Always update the stored
   balance from every notification that contains one.
4. Otherwise store with `needsAmount = true` and post a notification (channel "spending_amount", low importance) with an
   inline-reply `RemoteInput` "Сколько потратили в <merchant>?" → a `BroadcastReceiver` (`detection/AmountReplyReceiver`)
   parses the number (accepts "350", "350,50", "350р") → `setAmount` → updates the notification to a short confirmation and
   cancels it. Tapping the notification opens `TransactionRoute(id)`.

UI: «Траты» shows a tonal banner "N операций без суммы — уточнить" listing them (tap → transaction screen with the amount
field focused); transaction rows with needsAmount show "Сумма не указана" in an error-container pill.

# v5: Reminders, year recap, shared expenses

## Reminders
`domain/ReminderPlanner` (pure) picks what is due: active subscription, `0 <= daysLeft <= remindDaysBefore`, and no key
`id|paymentDate|lead` (lead 0 = day of payment) in SharedPreferences `reminders_sent`. So a late run catches up and each
payment is reminded once per lead time. `ReminderWorker` runs every 4 h (posts from 10:00) and once after app start,
reboot, app update (`BootReceiver`) and subscription edits. Actions: "Cancel subscription" (catalog `manageUrl`, else
the detail screen) and "Remind later" (`ReminderActionReceiver` -> `ReminderSnoozeWorker`: 19:00, else next morning,
never after the payment date).

## Year recap (`YearRoute`)
`domain/YearRecap`: forecast = `Summary.yearlyTotal` (active subscriptions). "Actually paid" is only this year's
recorded expenses that are linked to a subscription or categorised SUBSCRIPTIONS; nothing is derived from schedules.

## Shared expenses (`ui/debts`, `domain/Splits.kt`)
Room **version 5**, `Migration(4, 5)` adds `people`, `splits` (unique `transactionId`), `split_shares`, `settlements`.
All split money is `Long` minor units. `DebtCalculator` derives balances per person and currency: shares of splits I
paid, minus my share of splits they paid, minus settlements (> 0 they paid me). `SpendAdjustments` is what totals use:
an expense I split counts `amount - others' shares`; an income linked to a settlement counts `amount - repaid`. It is
passed to `SpendingCalculator.month` by Home, the Spending tab, Stats and the spending widgets. A split that someone
else paid does not touch spending (my later transfer to them is the expense). Deleting an operation deletes its split
and unlinks settlements (`SplitDao.deleteTransaction`); deleting a split keeps settlements, so money already returned
shows as owed back.

# v4: Promo filter and user-taught rules

Room schema 4 (`Migration(3, 4)`, never destructive): `transactions` gets `sourceChannel TEXT`, `shapeHash TEXT`,
`amountSource TEXT NOT NULL DEFAULT 'PARSED'` (PARSED | BALANCE | RULE | MANUAL); new table `amount_rules`
(id, kind AMOUNT|IGNORE, merchantKey, sourcePackage, channelId?, shapeHash?, label, amount?, currency?, category?,
createdAt, useCount) with a unique index on (kind, sourcePackage, merchantKey, shapeHash). Raw notification text is
never stored: only the channel id, a hash of the text "shape" (digits / amounts / masks / times replaced by `#`) and a
short human label.

## Detection (`detection/PromoFilter.kt`, `ChargeParser`, `TransactionResolver`)
* Metadata: `NotificationMeta` skips notifications whose channel id looks promotional (`promo`, `marketing`, `advert`,
  `news`, `offer`, `акци`, `реклам`, `новост`, ...) or whose category is `promo` / `recmnd` / `social`.
* Hard promo (`PromoFilter.isHardPromo`, always rejected): marketing verbs and words (получите, оформите, акция,
  розыгрыш, бонус, "кэшбэк/скидка до", "до N%", % годовых, обновите приложение, курс валют, ...), upcoming / failed
  operations (спишется, напоминаем, предстоящий, отклонено, ...), login / security / OTP texts, links
  (`http(s)://`, `domain.tld/path`; bare `www.` only without a card mask / balance), `!!`, `?` without context.
* Soft promo (`TX_AD`: скидка, кредит, ставка, депозит, рассрочка, одобрено, ...): rejected unless the text also has a
  card mask (`*1234`) or a balance word (Баланс / Доступно / Остаток / Қалдық).
* An amount directly preceded by "до" / "от" / "up to" is an offer bound, not a sum.
* An operation needs a real-operation signal: card / account mask or word, balance, merchant or transfer party, time
  stamp, a signal in another field (merchant-only title, ...), or the compact form "Покупка 350 ₽" / "Пополнение
  50 000 ₸" (one short line, amount right behind the operation word).
* Kazakh: сатып алу / төлем / аударым / төленді (expense), толықтыру / түсім / түсті (income), қалдық / қолжетімді.
* The resolver runs the hard-promo check on the whole notification before touching the balance tracker.

## User feedback
* "Это не операция" (row long-press, transaction detail) deletes the transaction and stores an IGNORE rule
  (`AmountRuleRepository.ignoreLike`); the listener skips notifications whose package + channel + shape hash match.
  Settings -> Траты -> «Игнорируемые уведомления» lists / deletes them.
* Amount-less purchases: when the amount is filled in (form switch «Запомнить для «…»» or the notification action
  «Указать и запомнить») an AMOUNT rule is created / updated and other amount-less rows of the same merchant and app are
  filled retroactively (snackbar «Заполнено ещё N операций»). `TransactionResolver.resolve(..., rules)` uses a matching
  rule (same package + merchantKey, else any package) after parsed amount and balance delta; such rows have
  `amountSource = RULE` and show a "по правилу" pill. Settings -> Траты -> «Запомненные суммы» edits / deletes rules.
* Both reply actions of the amount prompt need a MUTABLE PendingIntent (RemoteInput); nothing else in the app is mutable.

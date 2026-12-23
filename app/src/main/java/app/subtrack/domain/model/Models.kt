package app.subtrack.domain.model

import java.time.LocalDate

enum class PeriodUnit { DAY, WEEK, MONTH, YEAR }

data class BillingCycle(val count: Int = 1, val unit: PeriodUnit = PeriodUnit.MONTH)

enum class Category { VIDEO, MUSIC, GAMING, AI, SOFTWARE, CLOUD, NEWS, READING, FITNESS, EDUCATION, SHOPPING, MOBILE, VPN, OTHER }

enum class SubscriptionStatus { ACTIVE, PAUSED, CANCELLED }

enum class SubscriptionSource { MANUAL, NOTIFICATION, INSTALLED_APP, SHARED_TEXT }

data class Subscription(
    val id: Long = 0,
    val name: String,
    val serviceKey: String? = null,
    val price: Double,
    val currency: String,
    val cycle: BillingCycle = BillingCycle(),
    val startDate: LocalDate,
    val category: Category = Category.OTHER,
    val color: Int,
    val status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
    val isTrial: Boolean = false,
    val trialEndDate: LocalDate? = null,
    val remindDaysBefore: Int = 1,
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
    val merchant: String,
    val serviceKey: String? = null,
    val amount: Double? = null,
    val currency: String? = null,
    val detectedAt: Long = System.currentTimeMillis(),
    val sourceApp: String = "",
    val rawText: String = "",
    val kind: DetectionKind,
    val status: DetectionStatus = DetectionStatus.PENDING,
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val baseCurrency: String = "USD",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val remindersEnabled: Boolean = true,
    val defaultReminderDays: Int = 1,
    val notificationDetectionEnabled: Boolean = false,
    val onboardingDone: Boolean = false,
    val trackExpenses: Boolean = true,
    val trackIncome: Boolean = true,
    val spendingTrackingEnabled: Boolean = true,
)

data class ExchangeRates(
    val base: String = "USD",
    val rates: Map<String, Double>,
    val updatedAt: Long,
)

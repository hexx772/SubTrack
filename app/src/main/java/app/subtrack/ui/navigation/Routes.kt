package app.subtrack.ui.navigation

import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object SubscriptionsRoute
@Serializable data object StatsRoute
@Serializable data object SettingsRoute
@Serializable data class DetailRoute(val id: Long)
@Serializable data class EditRoute(val id: Long = 0, val detectedId: Long = 0, val serviceKey: String? = null)
@Serializable data object DetectedRoute
@Serializable data object OnboardingRoute
@Serializable data object SpendingRoute
@Serializable data class TransactionRoute(val id: Long)
@Serializable data class AddTransactionRoute(val type: String = "EXPENSE")
@Serializable data object AmountRulesRoute
@Serializable data object IgnoredRulesRoute
@Serializable data object SourcesRoute
@Serializable data object DebtsRoute
@Serializable data class DebtPersonRoute(val personId: Long)
@Serializable data class SplitRoute(val transactionId: Long = 0, val splitId: Long = 0)
@Serializable data object YearRoute

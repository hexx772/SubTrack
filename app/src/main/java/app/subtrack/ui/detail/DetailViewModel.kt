package app.subtrack.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.subtrack.AppContainer
import app.subtrack.domain.BillingCalculator
import app.subtrack.domain.CurrencyConverter
import app.subtrack.domain.catalog.ServiceCatalog
import app.subtrack.domain.model.ExchangeRates
import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.SubscriptionStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class DetailData(
    val sub: Subscription,
    val baseCurrency: String,
    val nextPayment: LocalDate,
    val daysLeft: Long,
    val priceInBase: Double?,
    val monthlyInBase: Double?,
    val yearlyInBase: Double?,
    val paymentsCount: Int,
    val spentOriginal: Double,
    val spentInBase: Double?,
    val upcoming: List<LocalDate>,
    val manageUrl: String,
)

sealed interface DetailUiState {
    data object Loading : DetailUiState
    data object NotFound : DetailUiState
    data class Ready(val data: DetailData) : DetailUiState
}

class DetailViewModel(private val container: AppContainer, private val id: Long) : ViewModel() {

    val state: StateFlow<DetailUiState> = combine(
        container.subscriptionRepository.observe(id),
        container.ratesRepository.observeRates(),
        container.settingsRepository.settings,
    ) { sub, rates, settings ->
        if (sub == null) DetailUiState.NotFound
        else DetailUiState.Ready(build(sub, rates, settings.baseCurrency))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DetailUiState.Loading)

    private fun build(sub: Subscription, rates: ExchangeRates, base: String): DetailData {
        val converter = CurrencyConverter(rates)
        val today = LocalDate.now()
        val next = BillingCalculator.nextPaymentDate(sub, today)
        val monthly = BillingCalculator.monthlyCost(sub.price, sub.cycle)
        val yearly = BillingCalculator.yearlyCost(sub.price, sub.cycle)

        // Payments made so far (count regardless of current status; trials pay nothing until they end).
        val trialEnd = sub.trialEndDate
        val inTrial = sub.isTrial && trialEnd != null && !trialEnd.isBefore(today)
        val from = if (sub.isTrial && trialEnd != null) trialEnd else sub.startDate
        val paid = if (inTrial) emptyList() else
            BillingCalculator.paymentsBetween(
                sub.copy(status = SubscriptionStatus.ACTIVE, isTrial = false, trialEndDate = null),
                from,
                today,
            )
        val spent = paid.size * sub.price

        var upcoming: List<LocalDate> = emptyList()
        if (sub.status == SubscriptionStatus.ACTIVE) {
            var years = 1L
            while (upcoming.size < 6 && years <= 8) {
                upcoming = BillingCalculator.paymentsBetween(sub, today, today.plusYears(years))
                years *= 2
            }
        }

        return DetailData(
            sub = sub,
            baseCurrency = base,
            nextPayment = next,
            daysLeft = BillingCalculator.daysUntil(next, today),
            priceInBase = converter.convert(sub.price, sub.currency, base),
            monthlyInBase = converter.convert(monthly, sub.currency, base),
            yearlyInBase = converter.convert(yearly, sub.currency, base),
            paymentsCount = paid.size,
            spentOriginal = spent,
            spentInBase = converter.convert(spent, sub.currency, base),
            upcoming = upcoming.take(6),
            manageUrl = ServiceCatalog.byKey(sub.serviceKey)?.manageUrl.orEmpty(),
        )
    }

    fun setStatus(status: SubscriptionStatus) {
        viewModelScope.launch { container.subscriptionRepository.setStatus(id, status) }
    }

    fun delete() {
        viewModelScope.launch { withContext(NonCancellable) { container.subscriptionRepository.delete(id) } }
    }
}

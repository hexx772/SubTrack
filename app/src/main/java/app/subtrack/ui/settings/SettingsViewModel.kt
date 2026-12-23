package app.subtrack.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.subtrack.AppContainer
import app.subtrack.domain.model.AppSettings
import app.subtrack.domain.model.ExchangeRates
import app.subtrack.domain.model.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val settingsRepo = container.settingsRepository

    val settings: StateFlow<AppSettings?> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val rates: StateFlow<ExchangeRates?> = container.ratesRepository.observeRates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val pendingCount: StateFlow<Int> = container.detectedChargeRepository.observePendingCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    var refreshing by mutableStateOf(false)
        private set

    fun refreshRates(onResult: (Boolean) -> Unit) {
        if (refreshing) return
        refreshing = true
        viewModelScope.launch {
            val ok = container.ratesRepository.refresh().isSuccess
            refreshing = false
            onResult(ok)
        }
    }

    fun setBaseCurrency(code: String) { viewModelScope.launch { settingsRepo.setBaseCurrency(code) } }
    fun setThemeMode(mode: ThemeMode) { viewModelScope.launch { settingsRepo.setThemeMode(mode) } }
    fun setDynamicColor(on: Boolean) { viewModelScope.launch { settingsRepo.setDynamicColor(on) } }
    fun setRemindersEnabled(on: Boolean) { viewModelScope.launch { settingsRepo.setRemindersEnabled(on) } }
    fun setDefaultReminderDays(days: Int) { viewModelScope.launch { settingsRepo.setDefaultReminderDays(days) } }
    fun setNotificationDetection(on: Boolean) { viewModelScope.launch { settingsRepo.setNotificationDetectionEnabled(on) } }
    fun setSpendingTracking(on: Boolean) { viewModelScope.launch { settingsRepo.setSpendingTrackingEnabled(on) } }
    fun setTrackExpenses(on: Boolean) { viewModelScope.launch { settingsRepo.setTrackExpenses(on) } }
    fun setTrackIncome(on: Boolean) { viewModelScope.launch { settingsRepo.setTrackIncome(on) } }
}

package app.subtrack.data.repo

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.subtrack.domain.Currencies
import app.subtrack.domain.model.AppSettings
import app.subtrack.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.settingsStore
    private val defaultCurrency = Currencies.defaultForLocale()

    private object Keys {
        val baseCurrency = stringPreferencesKey("base_currency")
        val themeMode = stringPreferencesKey("theme_mode")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val remindersEnabled = booleanPreferencesKey("reminders_enabled")
        val defaultReminderDays = intPreferencesKey("default_reminder_days")
        val notificationDetection = booleanPreferencesKey("notification_detection")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val trackExpenses = booleanPreferencesKey("track_expenses")
        val trackIncome = booleanPreferencesKey("track_income")
        val spendingTracking = booleanPreferencesKey("spending_tracking")
        val sources = stringPreferencesKey("notification_sources")
    }

    val settings: Flow<AppSettings> = store.data.catch { emit(emptyPreferences()) }.map { p ->
        AppSettings(
            baseCurrency = p[Keys.baseCurrency] ?: defaultCurrency,
            themeMode = p[Keys.themeMode]?.let { n -> ThemeMode.entries.firstOrNull { it.name == n } } ?: ThemeMode.SYSTEM,
            dynamicColor = p[Keys.dynamicColor] ?: true,
            remindersEnabled = p[Keys.remindersEnabled] ?: true,
            defaultReminderDays = p[Keys.defaultReminderDays] ?: 1,
            notificationDetectionEnabled = p[Keys.notificationDetection] ?: false,
            onboardingDone = p[Keys.onboardingDone] ?: false,
            trackExpenses = p[Keys.trackExpenses] ?: true,
            trackIncome = p[Keys.trackIncome] ?: true,
            spendingTrackingEnabled = p[Keys.spendingTracking] ?: true,
        )
    }

    suspend fun current(): AppSettings = settings.first()

    /** JSON of [SourceRepository]'s choices. */
    val sourcesJson: Flow<String> = store.data.catch { emit(emptyPreferences()) }.map { it[Keys.sources].orEmpty() }

    suspend fun editSourcesJson(change: (String) -> String) { store.edit { it[Keys.sources] = change(it[Keys.sources].orEmpty()) } }

    suspend fun setBaseCurrency(code: String) { store.edit { it[Keys.baseCurrency] = code } }
    suspend fun setThemeMode(mode: ThemeMode) { store.edit { it[Keys.themeMode] = mode.name } }
    suspend fun setDynamicColor(enabled: Boolean) { store.edit { it[Keys.dynamicColor] = enabled } }
    suspend fun setRemindersEnabled(enabled: Boolean) { store.edit { it[Keys.remindersEnabled] = enabled } }
    suspend fun setDefaultReminderDays(days: Int) { store.edit { it[Keys.defaultReminderDays] = days } }
    suspend fun setNotificationDetectionEnabled(enabled: Boolean) { store.edit { it[Keys.notificationDetection] = enabled } }
    suspend fun setOnboardingDone(done: Boolean) { store.edit { it[Keys.onboardingDone] = done } }
    suspend fun setTrackExpenses(enabled: Boolean) { store.edit { it[Keys.trackExpenses] = enabled } }
    suspend fun setTrackIncome(enabled: Boolean) { store.edit { it[Keys.trackIncome] = enabled } }
    suspend fun setSpendingTrackingEnabled(enabled: Boolean) { store.edit { it[Keys.spendingTracking] = enabled } }
}

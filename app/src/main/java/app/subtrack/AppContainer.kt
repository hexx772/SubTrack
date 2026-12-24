package app.subtrack

import android.content.Context
import app.subtrack.data.db.AppDatabase
import app.subtrack.data.repo.AmountRuleRepository
import app.subtrack.data.repo.DetectedChargeRepository
import app.subtrack.data.repo.RatesRepository
import app.subtrack.data.repo.SettingsRepository
import app.subtrack.data.repo.SourceRepository
import app.subtrack.detection.DiagnosticsStore
import app.subtrack.data.repo.SplitRepository
import app.subtrack.data.repo.SubscriptionRepository
import app.subtrack.data.repo.TransactionRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database: AppDatabase by lazy { AppDatabase.create(appContext) }

    val subscriptionRepository: SubscriptionRepository by lazy {
        SubscriptionRepository(appContext, database.subscriptionDao())
    }
    val detectedChargeRepository: DetectedChargeRepository by lazy {
        DetectedChargeRepository(database.detectedChargeDao())
    }
    val ratesRepository: RatesRepository by lazy { RatesRepository(appContext, database.ratesDao()) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }
    val transactionRepository: TransactionRepository by lazy {
        TransactionRepository(appContext, database.transactionDao(), database.splitDao())
    }
    val splitRepository: SplitRepository by lazy { SplitRepository(appContext, database.splitDao()) }
    val sourceRepository: SourceRepository by lazy {
        SourceRepository(settingsRepository)
    }
    val diagnostics: DiagnosticsStore by lazy { DiagnosticsStore.create(appContext) }
    val amountRuleRepository: AmountRuleRepository by lazy {
        AmountRuleRepository(appContext, database.amountRuleDao(), database.transactionDao())
    }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as SubTrackApp).container

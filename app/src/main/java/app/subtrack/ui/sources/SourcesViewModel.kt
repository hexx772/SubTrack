package app.subtrack.ui.sources

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.subtrack.AppContainer
import app.subtrack.detection.Diagnostics
import app.subtrack.detection.InstalledApp
import app.subtrack.detection.PaymentSources
import app.subtrack.detection.SourceApps
import app.subtrack.work.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SourceRow(val app: InstalledApp, val on: Boolean)

data class SourcesUi(
    val banks: List<SourceRow>,
    val smsAndWallets: List<SourceRow>,
    /** Installed apps that are not in the lists yet. */
    val others: List<InstalledApp>,
)

class SourcesViewModel(private val container: AppContainer) : ViewModel() {
    private class Installed(val apps: List<InstalledApp>, val known: Set<String>, val sms: String?)

    private val installed = MutableStateFlow<Installed?>(null)

    val state: StateFlow<SourcesUi?> = combine(installed, container.sourceRepository.observe()) { i, choices ->
        if (i == null) return@combine null
        val (listed, others) = i.apps.partition { it.packageName in choices || it.packageName in i.known }
        val (smsAndWallets, banks) = listed
            .map { SourceRow(it, choices[it.packageName]?.on ?: true) }
            .partition {
                val p = it.app.packageName
                p == i.sms || PaymentSources.isSmsApp(p) || PaymentSources.isWallet(p)
            }
        SourcesUi(banks, smsAndWallets, others)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val diagnostics: StateFlow<Diagnostics> = container.diagnostics.state

    /** Reads the installed apps; called on every resume so a freshly installed bank shows up. */
    fun load(context: Context) {
        val app = context.applicationContext
        viewModelScope.launch {
            installed.value = withContext(Dispatchers.IO) {
                container.diagnostics.prune()
                val apps = SourceApps.launchable(app)
                Installed(
                    apps,
                    apps.map { it.packageName }.filter { SourceApps.isKnownBank(app, it) }.toSet(),
                    SourceApps.defaultSmsApp(app),
                )
            }
        }
    }

    fun set(context: Context, packageName: String, on: Boolean) {
        NotificationHelper.cancelSourceAdded(context, packageName)
        viewModelScope.launch { container.sourceRepository.set(packageName, on) }
    }

    fun setDiagnostics(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { container.diagnostics.setEnabled(enabled) }
    }
}

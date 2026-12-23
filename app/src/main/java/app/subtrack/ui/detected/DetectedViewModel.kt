package app.subtrack.ui.detected

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.subtrack.AppContainer
import app.subtrack.domain.model.DetectedCharge
import app.subtrack.domain.model.DetectionStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DetectedViewModel(container: AppContainer) : ViewModel() {
    private val repo = container.detectedChargeRepository

    /** null until the first emission. */
    val pending: StateFlow<List<DetectedCharge>?> = repo.observePending()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun dismiss(id: Long) { viewModelScope.launch { repo.setStatus(id, DetectionStatus.DISMISSED) } }
    fun restore(id: Long) { viewModelScope.launch { repo.setStatus(id, DetectionStatus.PENDING) } }
}

package app.subtrack.ui.edit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.subtrack.AppContainer
import app.subtrack.domain.catalog.KnownService
import app.subtrack.domain.catalog.ServiceCatalog
import app.subtrack.domain.model.BillingCycle
import app.subtrack.domain.model.Category
import app.subtrack.domain.model.DetectedCharge
import app.subtrack.domain.model.DetectionKind
import app.subtrack.domain.model.DetectionStatus
import app.subtrack.domain.model.ExchangeRates
import app.subtrack.domain.model.PeriodUnit
import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.SubscriptionSource
import app.subtrack.domain.model.SubscriptionStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate

/** Swatches offered by the colour picker (ARGB). */
val EditPalette: List<Int> = listOf(
    0xFFE53935, 0xFFD81B60, 0xFF8E24AA, 0xFF5E35B1, 0xFF3949AB, 0xFF1E88E5,
    0xFF00ACC1, 0xFF00897B, 0xFF43A047, 0xFFFB8C00, 0xFF6D4C41, 0xFF546E7A,
).map { it.toInt() }

enum class CycleChoice { WEEKLY, MONTHLY, YEARLY, CUSTOM }

val ReminderOptions: List<Int> = listOf(-1, 0, 1, 2, 3, 7)

data class EditForm(
    val name: String = "",
    val priceText: String = "",
    val currency: String = "USD",
    val choice: CycleChoice = CycleChoice.MONTHLY,
    val customCount: Int = 1,
    val customUnit: PeriodUnit = PeriodUnit.MONTH,
    val startDate: LocalDate = LocalDate.now(),
    val category: Category = Category.OTHER,
    val color: Int = EditPalette[5],
    val isTrial: Boolean = false,
    val trialEnd: LocalDate? = null,
    val remindDays: Int = 1,
    val paymentMethod: String = "",
    val url: String = "",
    val notes: String = "",
    val serviceKey: String? = null,
) {
    val cycle: BillingCycle
        get() = when (choice) {
            CycleChoice.WEEKLY -> BillingCycle(1, PeriodUnit.WEEK)
            CycleChoice.MONTHLY -> BillingCycle(1, PeriodUnit.MONTH)
            CycleChoice.YEARLY -> BillingCycle(1, PeriodUnit.YEAR)
            CycleChoice.CUSTOM -> BillingCycle(customCount.coerceAtLeast(1), customUnit)
        }
}

private fun EditForm.withCycle(cycle: BillingCycle): EditForm = when {
    cycle.count == 1 && cycle.unit == PeriodUnit.WEEK -> copy(choice = CycleChoice.WEEKLY)
    cycle.count == 1 && cycle.unit == PeriodUnit.MONTH -> copy(choice = CycleChoice.MONTHLY)
    cycle.count == 1 && cycle.unit == PeriodUnit.YEAR -> copy(choice = CycleChoice.YEARLY)
    else -> copy(choice = CycleChoice.CUSTOM, customCount = cycle.count.coerceAtLeast(1), customUnit = cycle.unit)
}

private fun EditForm.withService(s: KnownService): EditForm {
    var f = copy(
        name = s.name,
        serviceKey = s.key,
        category = s.category,
        color = s.color.toInt(),
        url = s.url.ifBlank { url },
        currency = s.defaultCurrency ?: currency,
        priceText = s.defaultPrice?.let(::formatPriceInput) ?: priceText,
    )
    f = f.withCycle(s.defaultCycle)
    return f
}

fun formatPriceInput(value: Double): String =
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

class EditViewModel(
    private val container: AppContainer,
    private val id: Long,
    private val detectedId: Long,
    private val serviceKey: String?,
) : ViewModel() {

    var loading by mutableStateOf(true)
        private set
    var missing by mutableStateOf(false)
        private set
    var showPicker by mutableStateOf(false)
        private set
    var form by mutableStateOf(EditForm())
        private set
    var initial by mutableStateOf(EditForm())
        private set
    var baseCurrency by mutableStateOf("USD")
        private set
    var brandColor by mutableStateOf<Int?>(null)
        private set
    var triedSave by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set

    private var existing: Subscription? = null
    private var source: SubscriptionSource = SubscriptionSource.MANUAL

    val rates: StateFlow<ExchangeRates?> = container.ratesRepository.observeRates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            try {
                load()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (loading) {
                    form = EditForm(); initial = form
                    if (id > 0) missing = true else showPicker = true
                    loading = false
                }
            }
        }
    }

    private suspend fun load() {
        val settings = container.settingsRepository.current()
        baseCurrency = settings.baseCurrency
        var f = EditForm(currency = settings.baseCurrency, remindDays = settings.defaultReminderDays)
        when {
            id > 0 -> {
                val s = container.subscriptionRepository.get(id)
                if (s == null) {
                    missing = true
                } else {
                    existing = s
                    source = s.source
                    f = EditForm(
                        name = s.name,
                        priceText = formatPriceInput(s.price),
                        currency = s.currency,
                        startDate = s.startDate,
                        category = s.category,
                        color = s.color,
                        isTrial = s.isTrial,
                        trialEnd = s.trialEndDate,
                        remindDays = s.remindDaysBefore,
                        paymentMethod = s.paymentMethod,
                        url = s.url,
                        notes = s.notes,
                        serviceKey = s.serviceKey,
                    ).withCycle(s.cycle)
                    brandColor = s.color
                }
            }
            detectedId > 0 -> {
                val c: DetectedCharge? = container.detectedChargeRepository.get(detectedId)
                if (c != null) {
                    source = when (c.kind) {
                        DetectionKind.NOTIFICATION -> SubscriptionSource.NOTIFICATION
                        DetectionKind.INSTALLED_APP -> SubscriptionSource.INSTALLED_APP
                        DetectionKind.SHARED_TEXT -> SubscriptionSource.SHARED_TEXT
                    }
                    val svc = ServiceCatalog.byKey(c.serviceKey)
                    f = f.copy(name = c.merchant)
                    if (svc != null) {
                        f = f.withService(svc)
                        brandColor = svc.color.toInt()
                    }
                    if (c.amount != null && c.amount > 0) f = f.copy(priceText = formatPriceInput(c.amount))
                    if (!c.currency.isNullOrBlank()) f = f.copy(currency = c.currency.uppercase())
                }
            }
            serviceKey != null -> {
                ServiceCatalog.byKey(serviceKey)?.let {
                    f = f.withService(it)
                    brandColor = it.color.toInt()
                }
            }
            else -> showPicker = true
        }
        form = f
        initial = f
        loading = false
    }

    fun update(block: EditForm.() -> EditForm) {
        form = form.block()
    }

    fun setPrice(text: String) {
        var seenSep = false
        val clean = buildString {
            for (ch in text) {
                when {
                    ch.isDigit() -> append(ch)
                    (ch == '.' || ch == ',') && !seenSep -> { seenSep = true; append(ch) }
                }
            }
        }.take(12)
        form = form.copy(priceText = clean)
    }

    fun setTrial(enabled: Boolean) {
        form = form.copy(
            isTrial = enabled,
            trialEnd = if (enabled) form.trialEnd ?: LocalDate.now().plusDays(7) else form.trialEnd,
        )
    }

    fun pickService(service: KnownService?) {
        if (service != null) {
            form = form.withService(service)
            brandColor = service.color.toInt()
        }
        initial = form
        showPicker = false
    }

    val price: Double?
        get() = form.priceText.replace(',', '.').toDoubleOrNull()

    val nameError: Boolean get() = triedSave && form.name.isBlank()
    val priceError: Boolean get() = triedSave && (price ?: 0.0) <= 0.0

    fun buildSubscription(): Subscription {
        val f = form
        return Subscription(
            id = if (id > 0) id else 0,
            name = f.name.trim(),
            serviceKey = f.serviceKey,
            price = price ?: 0.0,
            currency = f.currency,
            cycle = f.cycle,
            startDate = f.startDate,
            category = f.category,
            color = f.color,
            status = existing?.status ?: SubscriptionStatus.ACTIVE,
            isTrial = f.isTrial,
            trialEndDate = if (f.isTrial) f.trialEnd else null,
            remindDaysBefore = f.remindDays,
            paymentMethod = f.paymentMethod.trim(),
            url = f.url.trim(),
            notes = f.notes.trim(),
            source = source,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
        )
    }

    fun save(onSaved: (Long) -> Unit) {
        triedSave = true
        if (saving || form.name.isBlank() || (price ?: 0.0) <= 0.0) return
        saving = true
        viewModelScope.launch {
            try {
                val newId = container.subscriptionRepository.upsert(buildSubscription())
                if (detectedId > 0) container.detectedChargeRepository.setStatus(detectedId, DetectionStatus.ACCEPTED)
                onSaved(newId)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                saving = false
            }
        }
    }
}

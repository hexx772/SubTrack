package app.subtrack.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import app.subtrack.domain.model.AmountSource
import app.subtrack.domain.model.Category
import app.subtrack.domain.model.RuleKind
import app.subtrack.domain.model.DetectionKind
import app.subtrack.domain.model.DetectionStatus
import app.subtrack.domain.model.PeriodUnit
import app.subtrack.domain.model.SubscriptionSource
import app.subtrack.domain.model.SubscriptionStatus
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.TxSource
import app.subtrack.domain.model.TxType
import java.time.LocalDate

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val serviceKey: String?,
    val price: Double,
    val currency: String,
    val cycleCount: Int,
    val cycleUnit: PeriodUnit,
    val startDate: LocalDate,
    val category: Category,
    val color: Int,
    val status: SubscriptionStatus,
    val isTrial: Boolean,
    val trialEndDate: LocalDate?,
    val remindDaysBefore: Int,
    val paymentMethod: String,
    val url: String,
    val notes: String,
    val source: SubscriptionSource,
    val createdAt: Long,
)

@Entity(
    tableName = "detected_charges",
    indices = [Index("status"), Index("serviceKey")],
)
data class DetectedChargeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val merchant: String,
    val serviceKey: String?,
    val amount: Double?,
    val currency: String?,
    val detectedAt: Long,
    val sourceApp: String,
    val rawText: String,
    val kind: DetectionKind,
    val status: DetectionStatus,
)

/** Single-row cache (id = 1) of the latest downloaded exchange rates as a JSON object. */
@Entity(tableName = "rates_cache")
data class RatesCacheEntity(
    @PrimaryKey val id: Int = 1,
    val ratesJson: String,
    val updatedAt: Long,
)

@Entity(
    tableName = "transactions",
    indices = [
        Index("timestamp"),
        Index("rawHash", unique = true),
        Index("category"),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TxType,
    val amount: Double,
    val currency: String,
    val merchant: String,
    val category: SpendCategory,
    val timestamp: Long,
    val note: String,
    val source: TxSource,
    val sourceApp: String,
    val subscriptionId: Long?,
    val rawHash: String?,
    @ColumnInfo(defaultValue = "0") val needsAmount: Boolean = false,
    val sourceChannel: String? = null,
    val shapeHash: String? = null,
    @ColumnInfo(defaultValue = "'PARSED'") val amountSource: AmountSource = AmountSource.PARSED,
)

@Entity(
    tableName = "amount_rules",
    indices = [Index(value = ["kind", "sourcePackage", "merchantKey", "shapeHash"], unique = true)],
)
data class AmountRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: RuleKind,
    val merchantKey: String,
    val sourcePackage: String,
    val channelId: String?,
    val shapeHash: String?,
    val label: String,
    val amount: Double?,
    val currency: String?,
    val category: SpendCategory?,
    val createdAt: Long,
    val useCount: Int,
)

@Entity(tableName = "people", indices = [Index(value = ["name"], unique = true)])
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(tableName = "splits", indices = [Index(value = ["transactionId"], unique = true)])
data class SplitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long?,
    val title: String,
    val currency: String,
    val totalMinor: Long,
    val myShareMinor: Long,
    val payerId: Long?,
    val timestamp: Long,
)

@Entity(tableName = "split_shares", indices = [Index("splitId"), Index("personId")])
data class SplitShareEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val splitId: Long,
    val personId: Long,
    val amountMinor: Long,
)

@Entity(tableName = "settlements", indices = [Index("personId"), Index("incomeTransactionId")])
data class SettlementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personId: Long,
    val currency: String,
    val amountMinor: Long,
    val timestamp: Long,
    val incomeTransactionId: Long?,
)

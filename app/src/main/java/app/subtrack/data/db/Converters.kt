package app.subtrack.data.db

import androidx.room.TypeConverter
import app.subtrack.domain.model.Category
import app.subtrack.domain.model.DetectionKind
import app.subtrack.domain.model.DetectionStatus
import app.subtrack.domain.model.PeriodUnit
import app.subtrack.domain.model.SubscriptionSource
import app.subtrack.domain.model.SubscriptionStatus
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.TxSource
import app.subtrack.domain.model.TxType
import java.time.LocalDate

class Converters {
    @TypeConverter fun dateToLong(d: LocalDate?): Long? = d?.toEpochDay()
    @TypeConverter fun longToDate(v: Long?): LocalDate? = v?.let(LocalDate::ofEpochDay)

    @TypeConverter fun periodToString(v: PeriodUnit): String = v.name
    @TypeConverter fun stringToPeriod(v: String): PeriodUnit = enumOr(v, PeriodUnit.MONTH)

    @TypeConverter fun categoryToString(v: Category): String = v.name
    @TypeConverter fun stringToCategory(v: String): Category = enumOr(v, Category.OTHER)

    @TypeConverter fun statusToString(v: SubscriptionStatus): String = v.name
    @TypeConverter fun stringToStatus(v: String): SubscriptionStatus = enumOr(v, SubscriptionStatus.ACTIVE)

    @TypeConverter fun sourceToString(v: SubscriptionSource): String = v.name
    @TypeConverter fun stringToSource(v: String): SubscriptionSource = enumOr(v, SubscriptionSource.MANUAL)

    @TypeConverter fun kindToString(v: DetectionKind): String = v.name
    @TypeConverter fun stringToKind(v: String): DetectionKind = enumOr(v, DetectionKind.NOTIFICATION)

    @TypeConverter fun detStatusToString(v: DetectionStatus): String = v.name
    @TypeConverter fun stringToDetStatus(v: String): DetectionStatus = enumOr(v, DetectionStatus.PENDING)

    @TypeConverter fun txTypeToString(v: TxType): String = v.name
    @TypeConverter fun stringToTxType(v: String): TxType = enumOr(v, TxType.EXPENSE)

    @TypeConverter fun txSourceToString(v: TxSource): String = v.name
    @TypeConverter fun stringToTxSource(v: String): TxSource = enumOr(v, TxSource.NOTIFICATION)

    @TypeConverter fun spendCategoryToString(v: SpendCategory): String = v.name
    @TypeConverter fun stringToSpendCategory(v: String): SpendCategory = enumOr(v, SpendCategory.OTHER)

    private inline fun <reified E : Enum<E>> enumOr(name: String, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default
}

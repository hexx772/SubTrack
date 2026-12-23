package app.subtrack.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SubscriptionEntity::class,
        DetectedChargeEntity::class,
        RatesCacheEntity::class,
        TransactionEntity::class,
        AmountRuleEntity::class,
        PersonEntity::class,
        SplitEntity::class,
        SplitShareEntity::class,
        SettlementEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun detectedChargeDao(): DetectedChargeDao
    abstract fun ratesDao(): RatesDao
    abstract fun transactionDao(): TransactionDao
    abstract fun amountRuleDao(): AmountRuleDao
    abstract fun splitDao(): SplitDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "subtrack.db")
                .addMigrations(Migrations.MIGRATION_1_2, Migrations.MIGRATION_2_3, Migrations.MIGRATION_3_4, Migrations.MIGRATION_4_5)
                .build() // never fallbackToDestructiveMigration: users keep their data
    }
}

object Migrations {
    /**
     * Must stay byte-identical to the `createSql` entries of the exported schema `2.json`
     * (verified by MigrationSchemaTest); `${TABLE_NAME}` is already substituted.
     */
    val SQL_1_2: List<String> = listOf(
        "CREATE TABLE IF NOT EXISTS `transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`type` TEXT NOT NULL, `amount` REAL NOT NULL, `currency` TEXT NOT NULL, `merchant` TEXT NOT NULL, " +
            "`category` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `note` TEXT NOT NULL, `source` TEXT NOT NULL, " +
            "`sourceApp` TEXT NOT NULL, `subscriptionId` INTEGER, `rawHash` TEXT)",
        "CREATE INDEX IF NOT EXISTS `index_transactions_timestamp` ON `transactions` (`timestamp`)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_transactions_rawHash` ON `transactions` (`rawHash`)",
        "CREATE INDEX IF NOT EXISTS `index_transactions_category` ON `transactions` (`category`)",
    )

    /** v3: transactions without an amount. Must match `3.json` (verified by MigrationSchemaTest). */
    val SQL_2_3: List<String> = listOf(
        "ALTER TABLE `transactions` ADD COLUMN `needsAmount` INTEGER NOT NULL DEFAULT 0",
    )

    /** v4: notification channel + shape hash + amount source on transactions, and the `amount_rules` table. Must match `4.json`. */
    val SQL_3_4: List<String> = listOf(
        "ALTER TABLE `transactions` ADD COLUMN `sourceChannel` TEXT",
        "ALTER TABLE `transactions` ADD COLUMN `shapeHash` TEXT",
        "ALTER TABLE `transactions` ADD COLUMN `amountSource` TEXT NOT NULL DEFAULT 'PARSED'",
        "CREATE TABLE IF NOT EXISTS `amount_rules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`kind` TEXT NOT NULL, `merchantKey` TEXT NOT NULL, `sourcePackage` TEXT NOT NULL, `channelId` TEXT, " +
            "`shapeHash` TEXT, `label` TEXT NOT NULL, `amount` REAL, `currency` TEXT, `category` TEXT, " +
            "`createdAt` INTEGER NOT NULL, `useCount` INTEGER NOT NULL)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_amount_rules_kind_sourcePackage_merchantKey_shapeHash` " +
            "ON `amount_rules` (`kind`, `sourcePackage`, `merchantKey`, `shapeHash`)",
    )

    /** v5: shared expenses. Only new tables, existing data is untouched. Must match `5.json`. */
    val SQL_4_5: List<String> = listOf(
        "CREATE TABLE IF NOT EXISTS `people` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
            "`createdAt` INTEGER NOT NULL)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_people_name` ON `people` (`name`)",
        "CREATE TABLE IF NOT EXISTS `splits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `transactionId` INTEGER, " +
            "`title` TEXT NOT NULL, `currency` TEXT NOT NULL, `totalMinor` INTEGER NOT NULL, " +
            "`myShareMinor` INTEGER NOT NULL, `payerId` INTEGER, `timestamp` INTEGER NOT NULL)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_splits_transactionId` ON `splits` (`transactionId`)",
        "CREATE TABLE IF NOT EXISTS `split_shares` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`splitId` INTEGER NOT NULL, `personId` INTEGER NOT NULL, `amountMinor` INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_split_shares_splitId` ON `split_shares` (`splitId`)",
        "CREATE INDEX IF NOT EXISTS `index_split_shares_personId` ON `split_shares` (`personId`)",
        "CREATE TABLE IF NOT EXISTS `settlements` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`personId` INTEGER NOT NULL, `currency` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, " +
            "`timestamp` INTEGER NOT NULL, `incomeTransactionId` INTEGER)",
        "CREATE INDEX IF NOT EXISTS `index_settlements_personId` ON `settlements` (`personId`)",
        "CREATE INDEX IF NOT EXISTS `index_settlements_incomeTransactionId` ON `settlements` (`incomeTransactionId`)",
    )

    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            SQL_4_5.forEach(db::execSQL)
        }
    }

    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            SQL_3_4.forEach(db::execSQL)
        }
    }

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            SQL_2_3.forEach(db::execSQL)
        }
    }

    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            SQL_1_2.forEach(db::execSQL)
        }
    }
}

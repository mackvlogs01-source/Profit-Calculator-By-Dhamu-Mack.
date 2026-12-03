package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FinancialRuleSetEntity::class,
        CustomRuleEntity::class,
        IncomeSourceEntity::class,
        IncomeEntryEntity::class,
        CancelledTiffinLogEntity::class,
        ExpenseDefinitionEntity::class,
        ExpenseOccurrenceEntity::class,
        ExtraExpenseEntity::class,
        ExtraBudgetActionEntity::class,
        MonthlySnapshotEntity::class,
        NotificationConfigEntity::class,
        WalletBalanceEntity::class,
        ExpectedPaymentEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class DhamuDatabase : RoomDatabase() {
    abstract fun ruleSetDao(): RuleSetDao
    abstract fun customRuleDao(): CustomRuleDao
    abstract fun incomeDao(): IncomeDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun extraExpenseDao(): ExtraExpenseDao
    abstract fun snapshotDao(): SnapshotDao
    abstract fun notificationAndWalletDao(): NotificationAndWalletDao
    abstract fun expectedPaymentDao(): ExpectedPaymentDao

    companion object {
        @Volatile
        private var INSTANCE: DhamuDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `expected_payments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `paymentType` TEXT NOT NULL,
                        `personOrName` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `paidAmount` REAL NOT NULL,
                        `expectedDateIso` TEXT NOT NULL,
                        `frequency` TEXT NOT NULL,
                        `customIntervalDays` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `completedAtIso` TEXT,
                        `settlementCount` INTEGER NOT NULL,
                        `monthKey` TEXT NOT NULL,
                        `createdAtIso` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Update Papa's recurring fixed income schedule from 7th & 17th to 17th & 27th
                db.execSQL(
                    """
                    UPDATE rule_sets
                    SET paymentDay1 = 17, paymentDay2 = 27
                    WHERE (paymentDay1 = 7 AND paymentDay2 = 17) OR (paymentDay1 = 17 AND paymentDay2 = 7)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE income_sources
                    SET paymentDay1 = 17, paymentDay2 = 27
                    WHERE (isTiffinBased = 1 OR frequency = 'TIFFIN_CYCLE')
                      AND ((paymentDay1 = 7 AND paymentDay2 = 17) OR (paymentDay1 = 17 AND paymentDay2 = 7))
                    """.trimIndent()
                )
                // Update pending/unreceived tiffin income entries whose due date was on the 7th to the 27th (or 17th for cycle 1)
                db.execSQL(
                    """
                    UPDATE income_entries
                    SET expectedDateIso = substr(monthKey, 1, 7) || '-27'
                    WHERE payableTiffins > 0
                      AND status != 'RECEIVED'
                      AND status != 'CANCELLED'
                      AND expectedDateIso LIKE '%-07'
                      AND (dedupKey LIKE '%_2' OR sourceName LIKE '%Payment 2%')
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE income_entries
                    SET expectedDateIso = substr(monthKey, 1, 7) || '-17'
                    WHERE payableTiffins > 0
                      AND status != 'RECEIVED'
                      AND status != 'CANCELLED'
                      AND expectedDateIso LIKE '%-07'
                      AND (dedupKey LIKE '%_1' OR sourceName LIKE '%Payment 1%')
                    """.trimIndent()
                )

                // 2. Remove Canteen from recurring expense definitions & future pending occurrences while preserving historical transactions
                db.execSQL(
                    """
                    DELETE FROM expense_definitions
                    WHERE LOWER(TRIM(name)) = 'canteen' OR LOWER(TRIM(category)) = 'canteen'
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    DELETE FROM expense_occurrences
                    WHERE (LOWER(TRIM(title)) = 'canteen' OR LOWER(TRIM(category)) = 'canteen')
                      AND status = 'PENDING'
                      AND dueDateIso >= date('now', '+5 hours', '+30 minutes')
                    """.trimIndent()
                )

                // 3. Deduplicate any existing duplicate unsettled expected payments
                db.execSQL(
                    """
                    DELETE FROM expected_payments
                    WHERE status != 'COMPLETED'
                      AND id NOT IN (
                        SELECT MIN(id)
                        FROM expected_payments
                        WHERE status != 'COMPLETED'
                        GROUP BY paymentType, LOWER(TRIM(personOrName)), expectedDateIso
                      )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): DhamuDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DhamuDatabase::class.java,
                    "dhamu_budget.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

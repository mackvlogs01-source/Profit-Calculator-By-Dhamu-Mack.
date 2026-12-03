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
    version = 2,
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

        fun getInstance(context: Context): DhamuDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DhamuDatabase::class.java,
                    "dhamu_budget.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
        WalletBalanceEntity::class
    ],
    version = 1,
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

    companion object {
        @Volatile
        private var INSTANCE: DhamuDatabase? = null

        fun getInstance(context: Context): DhamuDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DhamuDatabase::class.java,
                    "dhamu_budget.db"
                )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

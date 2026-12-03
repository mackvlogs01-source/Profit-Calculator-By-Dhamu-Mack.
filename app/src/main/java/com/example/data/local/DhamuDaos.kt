package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleSetDao {
    @Query("SELECT * FROM rule_sets ORDER BY versionNumber DESC")
    fun observeAllRuleSets(): Flow<List<FinancialRuleSetEntity>>

    @Query("SELECT * FROM rule_sets ORDER BY versionNumber DESC")
    suspend fun getAllRuleSets(): List<FinancialRuleSetEntity>

    @Query("SELECT * FROM rule_sets WHERE isActive = 1 ORDER BY versionNumber DESC LIMIT 1")
    suspend fun getActiveRuleSet(): FinancialRuleSetEntity?

    @Query("SELECT * FROM rule_sets WHERE versionNumber = :version LIMIT 1")
    suspend fun getByVersion(version: Int): FinancialRuleSetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRuleSet(ruleSet: FinancialRuleSetEntity): Long

    @Update
    suspend fun updateRuleSet(ruleSet: FinancialRuleSetEntity)

    @Query("UPDATE rule_sets SET isActive = 0")
    suspend fun deactivateAll()

    @Query("DELETE FROM rule_sets")
    suspend fun deleteAll()
}

@Dao
interface CustomRuleDao {
    @Query("SELECT * FROM custom_rules ORDER BY priorityOrder ASC, id ASC")
    fun observeAll(): Flow<List<CustomRuleEntity>>

    @Query("SELECT * FROM custom_rules ORDER BY priorityOrder ASC, id ASC")
    suspend fun getAll(): List<CustomRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: CustomRuleEntity): Long

    @Update
    suspend fun update(rule: CustomRuleEntity)

    @Delete
    suspend fun delete(rule: CustomRuleEntity)

    @Query("DELETE FROM custom_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM custom_rules")
    suspend fun deleteAll()
}

@Dao
interface IncomeDao {
    @Query("SELECT * FROM income_sources ORDER BY id ASC")
    fun observeSources(): Flow<List<IncomeSourceEntity>>

    @Query("SELECT * FROM income_sources ORDER BY id ASC")
    suspend fun getSources(): List<IncomeSourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSource(source: IncomeSourceEntity): Long

    @Update
    suspend fun updateSource(source: IncomeSourceEntity)

    @Query("DELETE FROM income_sources WHERE id = :id")
    suspend fun deleteSourceById(id: Long)

    @Query("DELETE FROM income_sources")
    suspend fun deleteAllSources()

    @Query("SELECT * FROM income_entries ORDER BY expectedDateIso ASC, id ASC")
    fun observeAllEntries(): Flow<List<IncomeEntryEntity>>

    @Query("SELECT * FROM income_entries WHERE monthKey = :monthKey ORDER BY expectedDateIso ASC, id ASC")
    fun observeEntriesForMonth(monthKey: String): Flow<List<IncomeEntryEntity>>

    @Query("SELECT * FROM income_entries WHERE monthKey = :monthKey ORDER BY expectedDateIso ASC, id ASC")
    suspend fun getEntriesForMonth(monthKey: String): List<IncomeEntryEntity>

    @Query("SELECT * FROM income_entries ORDER BY expectedDateIso ASC")
    suspend fun getAllEntries(): List<IncomeEntryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntryIgnore(entry: IncomeEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplaceEntry(entry: IncomeEntryEntity): Long

    @Update
    suspend fun updateEntry(entry: IncomeEntryEntity)

    @Query("DELETE FROM income_entries WHERE id = :id")
    suspend fun deleteEntryById(id: Long)

    @Query("DELETE FROM income_entries WHERE sourceId = :sourceId AND monthKey = :monthKey")
    suspend fun deleteEntriesForSourceAndMonth(sourceId: Long, monthKey: String)

    @Query("DELETE FROM income_entries")
    suspend fun deleteAllEntries()

    @Query("SELECT * FROM cancelled_tiffin_logs ORDER BY dateIso DESC")
    fun observeAllCancelledLogs(): Flow<List<CancelledTiffinLogEntity>>

    @Query("SELECT * FROM cancelled_tiffin_logs WHERE monthKey = :monthKey ORDER BY dateIso ASC")
    fun observeCancelledLogsForMonth(monthKey: String): Flow<List<CancelledTiffinLogEntity>>

    @Query("SELECT * FROM cancelled_tiffin_logs WHERE monthKey = :monthKey ORDER BY dateIso ASC")
    suspend fun getCancelledLogsForMonth(monthKey: String): List<CancelledTiffinLogEntity>

    @Query("SELECT * FROM cancelled_tiffin_logs")
    suspend fun getAllCancelledLogs(): List<CancelledTiffinLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCancelledLog(log: CancelledTiffinLogEntity): Long

    @Query("DELETE FROM cancelled_tiffin_logs WHERE id = :id")
    suspend fun deleteCancelledLogById(id: Long)

    @Query("DELETE FROM cancelled_tiffin_logs")
    suspend fun deleteAllCancelledLogs()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expense_definitions ORDER BY id ASC")
    fun observeDefinitions(): Flow<List<ExpenseDefinitionEntity>>

    @Query("SELECT * FROM expense_definitions ORDER BY id ASC")
    suspend fun getDefinitions(): List<ExpenseDefinitionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDefinition(def: ExpenseDefinitionEntity): Long

    @Update
    suspend fun updateDefinition(def: ExpenseDefinitionEntity)

    @Query("DELETE FROM expense_definitions WHERE id = :id")
    suspend fun deleteDefinitionById(id: Long)

    @Query("DELETE FROM expense_definitions")
    suspend fun deleteAllDefinitions()

    @Query("SELECT * FROM expense_occurrences ORDER BY dueDateIso ASC, id ASC")
    fun observeAllOccurrences(): Flow<List<ExpenseOccurrenceEntity>>

    @Query("SELECT * FROM expense_occurrences WHERE monthKey = :monthKey ORDER BY dueDateIso ASC, id ASC")
    fun observeOccurrencesForMonth(monthKey: String): Flow<List<ExpenseOccurrenceEntity>>

    @Query("SELECT * FROM expense_occurrences WHERE monthKey = :monthKey ORDER BY dueDateIso ASC, id ASC")
    suspend fun getOccurrencesForMonth(monthKey: String): List<ExpenseOccurrenceEntity>

    @Query("SELECT * FROM expense_occurrences ORDER BY dueDateIso ASC")
    suspend fun getAllOccurrences(): List<ExpenseOccurrenceEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOccurrenceIgnore(occ: ExpenseOccurrenceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplaceOccurrence(occ: ExpenseOccurrenceEntity): Long

    @Update
    suspend fun updateOccurrence(occ: ExpenseOccurrenceEntity)

    @Query("DELETE FROM expense_occurrences WHERE id = :id")
    suspend fun deleteOccurrenceById(id: Long)

    @Query("DELETE FROM expense_occurrences WHERE definitionId = :defId AND status = 'PENDING'")
    suspend fun deletePendingForDefinition(defId: Long)

    @Query("DELETE FROM expense_definitions WHERE LOWER(TRIM(name)) = 'canteen' OR LOWER(TRIM(category)) = 'canteen'")
    suspend fun deleteCanteenDefinitions()

    @Query("DELETE FROM expense_occurrences WHERE (LOWER(TRIM(title)) = 'canteen' OR LOWER(TRIM(category)) = 'canteen') AND status = 'PENDING' AND dueDateIso >= :todayIso")
    suspend fun deletePendingCanteenFuture(todayIso: String)

    @Query("DELETE FROM expense_occurrences")
    suspend fun deleteAllOccurrences()
}

@Dao
interface ExtraExpenseDao {
    @Query("SELECT * FROM extra_expenses ORDER BY dateIso DESC, id DESC")
    fun observeAllExtraExpenses(): Flow<List<ExtraExpenseEntity>>

    @Query("SELECT * FROM extra_expenses WHERE monthKey = :monthKey ORDER BY dateIso DESC, id DESC")
    fun observeExtraExpensesForMonth(monthKey: String): Flow<List<ExtraExpenseEntity>>

    @Query("SELECT * FROM extra_expenses WHERE monthKey = :monthKey ORDER BY dateIso DESC, id DESC")
    suspend fun getExtraExpensesForMonth(monthKey: String): List<ExtraExpenseEntity>

    @Query("SELECT * FROM extra_expenses")
    suspend fun getAllExtraExpenses(): List<ExtraExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExtraExpense(item: ExtraExpenseEntity): Long

    @Update
    suspend fun updateExtraExpense(item: ExtraExpenseEntity)

    @Query("DELETE FROM extra_expenses WHERE id = :id")
    suspend fun deleteExtraExpenseById(id: Long)

    @Query("DELETE FROM extra_expenses")
    suspend fun deleteAllExtraExpenses()

    @Query("SELECT * FROM extra_budget_actions ORDER BY dateIso DESC, id DESC")
    fun observeAllActions(): Flow<List<ExtraBudgetActionEntity>>

    @Query("SELECT * FROM extra_budget_actions WHERE monthKey = :monthKey ORDER BY dateIso DESC")
    suspend fun getActionsForMonth(monthKey: String): List<ExtraBudgetActionEntity>

    @Query("SELECT * FROM extra_budget_actions")
    suspend fun getAllActions(): List<ExtraBudgetActionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAction(action: ExtraBudgetActionEntity): Long

    @Query("DELETE FROM extra_budget_actions WHERE id = :id")
    suspend fun deleteActionById(id: Long)

    @Query("DELETE FROM extra_budget_actions")
    suspend fun deleteAllActions()
}

@Dao
interface SnapshotDao {
    @Query("SELECT * FROM monthly_snapshots ORDER BY monthKey ASC")
    fun observeAllSnapshots(): Flow<List<MonthlySnapshotEntity>>

    @Query("SELECT * FROM monthly_snapshots ORDER BY monthKey ASC")
    suspend fun getAllSnapshots(): List<MonthlySnapshotEntity>

    @Query("SELECT * FROM monthly_snapshots WHERE monthKey = :monthKey LIMIT 1")
    fun observeSnapshot(monthKey: String): Flow<MonthlySnapshotEntity?>

    @Query("SELECT * FROM monthly_snapshots WHERE monthKey = :monthKey LIMIT 1")
    suspend fun getSnapshot(monthKey: String): MonthlySnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplaceSnapshot(snapshot: MonthlySnapshotEntity): Long

    @Query("DELETE FROM monthly_snapshots WHERE monthKey = :monthKey")
    suspend fun deleteSnapshot(monthKey: String)

    @Query("DELETE FROM monthly_snapshots")
    suspend fun deleteAll()
}

@Dao
interface NotificationAndWalletDao {
    @Query("SELECT * FROM notification_configs ORDER BY id ASC")
    fun observeNotificationConfigs(): Flow<List<NotificationConfigEntity>>

    @Query("SELECT * FROM notification_configs ORDER BY id ASC")
    suspend fun getNotificationConfigs(): List<NotificationConfigEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplaceConfig(config: NotificationConfigEntity): Long

    @Update
    suspend fun updateConfig(config: NotificationConfigEntity)

    @Query("DELETE FROM notification_configs")
    suspend fun deleteAllConfigs()

    @Query("SELECT * FROM wallet_balances WHERE id = 1 LIMIT 1")
    fun observeWalletBalance(): Flow<WalletBalanceEntity?>

    @Query("SELECT * FROM wallet_balances WHERE id = 1 LIMIT 1")
    suspend fun getWalletBalance(): WalletBalanceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplaceWallet(wallet: WalletBalanceEntity)

    @Query("DELETE FROM wallet_balances")
    suspend fun deleteAllWallets()
}

@Dao
interface ExpectedPaymentDao {
    @Query("SELECT * FROM expected_payments ORDER BY expectedDateIso ASC, id ASC")
    fun observeAll(): Flow<List<ExpectedPaymentEntity>>

    @Query("SELECT * FROM expected_payments ORDER BY expectedDateIso ASC, id ASC")
    suspend fun getAll(): List<ExpectedPaymentEntity>

    @Query("SELECT * FROM expected_payments WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ExpectedPaymentEntity?

    @Query("SELECT * FROM expected_payments WHERE paymentType = :type AND LOWER(TRIM(personOrName)) = LOWER(TRIM(:name)) AND expectedDateIso = :dateIso AND status != 'COMPLETED' LIMIT 1")
    suspend fun findMatchingPending(type: String, name: String, dateIso: String): ExpectedPaymentEntity?

    @Query("SELECT * FROM expected_payments WHERE paymentType = :type AND LOWER(TRIM(personOrName)) = LOWER(TRIM(:name)) AND expectedDateIso = :dateIso AND id != :excludeId AND status != 'COMPLETED' LIMIT 1")
    suspend fun findDuplicateActive(type: String, name: String, dateIso: String, excludeId: Long = 0L): ExpectedPaymentEntity?

    @Query("SELECT * FROM expected_payments WHERE paymentType = :type AND LOWER(TRIM(personOrName)) = LOWER(TRIM(:name)) AND expectedDateIso = :dateIso AND ABS(amount - :amount) < 0.01 AND id != :excludeId LIMIT 1")
    suspend fun findExactDuplicate(type: String, name: String, dateIso: String, amount: Double, excludeId: Long = 0L): ExpectedPaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplace(item: ExpectedPaymentEntity): Long

    @Update
    suspend fun update(item: ExpectedPaymentEntity)

    @Query("DELETE FROM expected_payments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM expected_payments")
    suspend fun deleteAll()
}


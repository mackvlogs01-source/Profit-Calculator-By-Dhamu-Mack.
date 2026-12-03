package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "rule_sets")
data class FinancialRuleSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val versionNumber: Int,
    val effectiveFromMonth: String, // YYYY-MM
    val applyScope: String, // SELECTED_MONTH, FUTURE_MONTHS, ALL_MONTHS
    val createdAtIso: String,
    val note: String = "",
    // Income rules
    val tiffinPrice: Double = 75.0,
    val tiffinsPerDay: Int = 2,
    val maxPayableDaysPerPayment: Int = 15,
    val additionalIncomePerPayment: Double = 400.0,
    val paymentDay1: Int = 17,
    val paymentDay2: Int = 27,
    val defaultMonthlyCancelledTiffins: Int = 7,
    // Savings rules
    val savingsPercentage: Double = 50.0,
    val minBasicSavings: Double = 100.0,
    val maxBasicSavings: Double = 1000.0,
    val savingsRoundingMultiple: Double = 100.0,
    val savingsTargetMultiple: Double = 500.0,
    val maxAdjustmentTransfer: Double = 200.0,
    val protectedReserve: Double = 150.0,
    val maxExtraExpenseBudget: Double = 1000.0,
    // Enable/disable individual calculation rules
    val enableBasicSavingsRule: Boolean = true,
    val enableSavingsLimitsRule: Boolean = true,
    val enableTargetAdjustmentRule: Boolean = true,
    val enableExtraOverflowRule: Boolean = true,
    val enableCustomRules: Boolean = true,
    // Execution order (comma-separated RuleStepType IDs)
    val executionOrderCsv: String = "BASIC_SAVINGS,SAVINGS_LIMITS,TARGET_ADJUSTMENT,EXTRA_BUDGET_OVERFLOW,CUSTOM_RULES",
    val isActive: Boolean = true
)

@Serializable
@Entity(tableName = "custom_rules")
data class CustomRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val priorityOrder: Int = 1,
    val enabled: Boolean = true,
    val effectiveFromMonth: String = "2026-12",
    val applyScope: String = "ALL_MONTHS",
    // IF condition 1
    val cond1LeftMetric: String, // e.g., REMAINING_BALANCE, TOTAL_INCOME, TOTAL_EXPENSES, BASIC_SAVINGS, EXTRA_BUDGET, CANCELLED_TIFFINS
    val cond1Operator: String,   // GT, GTE, LT, LTE, EQ, NEQ
    val cond1RightValue: Double,
    // Optional AND / OR condition 2
    val logicalOp: String = "NONE", // NONE, AND, OR
    val cond2LeftMetric: String = "TOTAL_INCOME",
    val cond2Operator: String = "GT",
    val cond2RightValue: Double = 0.0,
    // THEN action
    val targetField: String,     // FINAL_SAVINGS, EXTRA_BUDGET, BASIC_SAVINGS
    val actionOp: String,        // ADD, SUBTRACT, ADD_PERCENT, SUBTRACT_PERCENT, SET, TRANSFER_EXTRA_TO_SAVINGS
    val actionValue: Double
)

@Serializable
@Entity(tableName = "income_sources")
data class IncomeSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val frequency: String, // TIFFIN_CYCLE, DAILY, WEEKLY, MONTHLY, CUSTOM_INTERVAL, ONE_TIME
    val isTiffinBased: Boolean = false,
    val fixedAmount: Double = 0.0,
    val tiffinsPerDay: Int = 2,
    val pricePerTiffin: Double = 75.0,
    val maxPayableDaysPerPayment: Int = 15,
    val additionalFixedIncomePerPayment: Double = 400.0,
    val paymentDay1: Int = 17,
    val paymentDay2: Int = 27,
    val intervalDays: Int = 30,
    val startDateIso: String = "2026-12-02",
    val endDateIso: String? = null,
    val isActive: Boolean = true,
    val notes: String = ""
)

@Serializable
@Entity(
    tableName = "income_entries",
    indices = [Index(value = ["dedupKey"], unique = true)]
)
data class IncomeEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: Long,
    val sourceName: String,
    val monthKey: String, // Financial month attribution e.g. 2026-12 (prevents cross-month double counting!)
    val expectedDateIso: String,
    val receivedDateIso: String? = null,
    val payableTiffins: Int = 0,
    val cancelledTiffins: Int = 0,
    val tiffinPrice: Double = 75.0,
    val additionalIncome: Double = 0.0,
    val expectedAmount: Double,
    val actualReceivedAmount: Double? = null,
    val isOverride: Boolean = false,
    val status: String = "EXPECTED", // EXPECTED, RECEIVED, PARTIAL, CANCELLED
    val notes: String = "",
    val dedupKey: String
)

@Serializable
@Entity(tableName = "cancelled_tiffin_logs")
data class CancelledTiffinLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: Long,
    val monthKey: String,
    val dateIso: String,
    val cancelledCount: Int = 1,
    val note: String = ""
)

@Serializable
@Entity(tableName = "expense_definitions")
data class ExpenseDefinitionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amount: Double,
    val category: String = "General",
    val expenseType: String, // ONE_TIME, RECURRING
    val frequency: String,   // ONCE, DAILY, EVERY_N_DAYS, WEEKLY, MONTHLY_ON_DAY, MONTHLY_SAME_DAY, CUSTOM_INTERVAL
    val intervalDays: Int = 1,
    val dayOfMonth: Int = 1,
    val startDateIso: String,
    val endDateIso: String? = null,
    val isPaused: Boolean = false,
    val notes: String = ""
)

@Serializable
@Entity(
    tableName = "expense_occurrences",
    indices = [Index(value = ["dedupKey"], unique = true)]
)
data class ExpenseOccurrenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val definitionId: Long,
    val title: String,
    val category: String = "General",
    val expenseType: String, // ONE_TIME, RECURRING
    val monthKey: String,    // Current financial month shown
    val originalMonthKey: String, // Month originally generated (prevents double counting on carry-forward)
    val dueDateIso: String,
    val amountDue: Double,
    val amountPaid: Double = 0.0,
    val status: String = "PENDING", // PENDING, PAID, PARTIAL, OVERDUE, CANCELLED
    val isCarriedForward: Boolean = false,
    val paidDateIso: String? = null,
    val notes: String = "",
    val dedupKey: String
)

@Serializable
@Entity(tableName = "extra_expenses")
data class ExtraExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val monthKey: String,
    val title: String,
    val amount: Double,
    val dateIso: String,
    val category: String = "Personal",
    val notes: String = ""
)

@Serializable
@Entity(tableName = "extra_budget_actions")
data class ExtraBudgetActionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val monthKey: String,
    val actionType: String, // TRANSFER_TO_SAVINGS, CARRY_FORWARD_NEXT_MONTH
    val amount: Double,
    val dateIso: String,
    val note: String = ""
)

@Serializable
@Entity(
    tableName = "monthly_snapshots",
    indices = [Index(value = ["monthKey"], unique = true)]
)
data class MonthlySnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val monthKey: String,
    val periodStartIso: String,
    val periodEndIso: String,
    val expectedIncome: Double,
    val actualReceivedIncome: Double,
    val totalExpenses: Double,
    val paidExpenses: Double,
    val pendingExpenses: Double,
    val cancelledTiffins: Int,
    val remainingBalance: Double,
    val deficitAmount: Double,
    val basicSavings: Double,
    val adjustmentTransferToSavings: Double,
    val overflowTransferToSavings: Double,
    val manualTransferToSavings: Double,
    val finalSavings: Double,
    val allocatedExtraBudget: Double,
    val actualExtraSpending: Double,
    val protectedReserve: Double,
    val freelySpendableBudget: Double,
    val carriedForwardExtraIn: Double = 0.0,
    val carriedForwardExtraOut: Double = 0.0,
    val appliedRuleVersion: Int,
    val isLocked: Boolean = false,
    val updatedAtIso: String
)

@Serializable
@Entity(
    tableName = "notification_configs",
    indices = [Index(value = ["typeId"], unique = true)]
)
data class NotificationConfigEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val typeId: String,
    val title: String,
    val enabled: Boolean = true,
    val hour: Int = 9,
    val minute: Int = 0,
    val daysBefore: Int = 1,
    val customNote: String = ""
)

@Serializable
@Entity(tableName = "wallet_balances")
data class WalletBalanceEntity(
    @PrimaryKey val id: Int = 1,
    val openingCashBalance: Double = 400.0,
    val currentCashAdjustment: Double = 0.0,
    val note: String = "Original cash balance kept separate from monthly records",
    val updatedAtIso: String = "2026-12-02"
)

@Serializable
@Entity(tableName = "expected_payments")
data class ExpectedPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val paymentType: String, // EXPECTED_INCOME, EXPECTED_EXPENSE
    val personOrName: String,
    val amount: Double,
    val paidAmount: Double = 0.0,
    val expectedDateIso: String, // YYYY-MM-DD
    val frequency: String = "ONE_TIME", // ONE_TIME, DAILY, WEEKLY, MONTHLY, CUSTOM
    val customIntervalDays: Int = 7,
    val status: String = "PENDING", // PENDING, PARTIAL, COMPLETED
    val notes: String = "",
    val completedAtIso: String? = null,
    val settlementCount: Int = 0,
    val monthKey: String, // YYYY-MM
    val createdAtIso: String
)


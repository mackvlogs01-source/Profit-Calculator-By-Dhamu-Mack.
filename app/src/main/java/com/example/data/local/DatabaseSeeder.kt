package com.example.data.local

import androidx.room.withTransaction
import com.example.domain.engine.FinancialRuleEngine
import com.example.domain.model.DateUtils
import com.example.domain.model.ExpenseFrequency
import com.example.domain.model.ExpenseType
import com.example.domain.model.IncomeFrequency
import com.example.domain.model.NotificationType
import com.example.domain.model.RuleScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object DatabaseSeeder {

    private val seedMutex = Mutex()

    suspend fun seedInitialDataIfEmpty(db: DhamuDatabase, settingsDataStore: SettingsDataStore? = null) {
        seedMutex.withLock {
            var seededFresh = false
            db.withTransaction {
                val existingRules = db.ruleSetDao().getAllRuleSets()
                if (existingRules.isNotEmpty()) {
                    // Idempotently ensure baseline wallet/notification rows exist without overwriting user data
                    if (db.notificationAndWalletDao().getWalletBalance() == null) {
                        db.notificationAndWalletDao().insertOrReplaceWallet(
                            WalletBalanceEntity(
                                id = 1,
                                openingCashBalance = 400.0,
                                currentCashAdjustment = 0.0,
                                note = "Original ₹400 cash balance kept separate from monthly budget records",
                                updatedAtIso = "2026-12-02"
                            )
                        )
                    }
                    if (db.notificationAndWalletDao().getNotificationConfigs().isEmpty()) {
                        defaultNotificationConfigs().forEach {
                            db.notificationAndWalletDao().insertOrReplaceConfig(it)
                        }
                    }
                    return@withTransaction
                }

                // 1. Default Version 1 Financial Rule Set
                val defaultRuleSet = FinancialRuleSetEntity(
                    versionNumber = 1,
                    effectiveFromMonth = "2026-12",
                    applyScope = RuleScope.ALL_MONTHS.name,
                    createdAtIso = "2026-12-02",
                    note = "Initial default rules (Tiffin ₹75×2, 50% savings, ₹150 protected reserve)",
                    tiffinPrice = 75.0,
                    tiffinsPerDay = 2,
                    maxPayableDaysPerPayment = 15,
                    additionalIncomePerPayment = 400.0,
                    paymentDay1 = 7,
                    paymentDay2 = 17,
                    defaultMonthlyCancelledTiffins = 7,
                    savingsPercentage = 50.0,
                    minBasicSavings = 100.0,
                    maxBasicSavings = 1000.0,
                    savingsRoundingMultiple = 100.0,
                    savingsTargetMultiple = 500.0,
                    maxAdjustmentTransfer = 200.0,
                    protectedReserve = 150.0,
                    maxExtraExpenseBudget = 1000.0,
                    isActive = true
                )
                db.ruleSetDao().insertRuleSet(defaultRuleSet)

                // 2. Separate Opening Cash Balance (₹400)
                db.notificationAndWalletDao().insertOrReplaceWallet(
                    WalletBalanceEntity(
                        id = 1,
                        openingCashBalance = 400.0,
                        currentCashAdjustment = 0.0,
                        note = "Original ₹400 cash balance kept separate from monthly budget records",
                        updatedAtIso = "2026-12-02"
                    )
                )

        // 3. Default Income Source: Father (Tiffin Cycle)
        val fatherSourceId = db.incomeDao().insertSource(
            IncomeSourceEntity(
                name = "Father",
                frequency = IncomeFrequency.TIFFIN_CYCLE.name,
                isTiffinBased = true,
                fixedAmount = 0.0,
                tiffinsPerDay = 2,
                pricePerTiffin = 75.0,
                maxPayableDaysPerPayment = 15,
                additionalFixedIncomePerPayment = 400.0,
                paymentDay1 = 7,
                paymentDay2 = 17,
                startDateIso = "2026-12-02",
                isActive = true,
                notes = "Default tiffin-based allowance (Max ₹5,300/month before cancellations)"
            )
        )

        // Preloaded December 2026 Income Entries (6 cancelled tiffins -> ₹2,500 + ₹2,350 = ₹4,850)
        db.incomeDao().insertOrReplaceEntry(
            IncomeEntryEntity(
                sourceId = fatherSourceId,
                sourceName = "Father (Payment 1)",
                monthKey = "2026-12",
                expectedDateIso = "2026-12-17",
                payableTiffins = 30,
                cancelledTiffins = 2,
                tiffinPrice = 75.0,
                additionalIncome = 400.0,
                expectedAmount = 2500.0,
                status = "EXPECTED",
                notes = "Preloaded Dec 2026 Payment 1 (2 cancelled tiffins)",
                dedupKey = "inc_${fatherSourceId}_2026-12_1"
            )
        )
        db.incomeDao().insertOrReplaceEntry(
            IncomeEntryEntity(
                sourceId = fatherSourceId,
                sourceName = "Father (Payment 2)",
                monthKey = "2026-12",
                expectedDateIso = "2027-01-07",
                payableTiffins = 30,
                cancelledTiffins = 4,
                tiffinPrice = 75.0,
                additionalIncome = 400.0,
                expectedAmount = 2350.0,
                status = "EXPECTED",
                notes = "Preloaded Dec 2026 Payment 2 (expected 07-01-2027; attributed to Dec 2026)",
                dedupKey = "inc_${fatherSourceId}_2026-12_2"
            )
        )

        // Preloaded January 2027 Income Entries (7 cancelled tiffins -> ₹2,425 + ₹2,350 = ₹4,775)
        db.incomeDao().insertOrReplaceEntry(
            IncomeEntryEntity(
                sourceId = fatherSourceId,
                sourceName = "Father (Payment 1)",
                monthKey = "2027-01",
                expectedDateIso = "2027-01-17",
                payableTiffins = 30,
                cancelledTiffins = 3,
                tiffinPrice = 75.0,
                additionalIncome = 400.0,
                expectedAmount = 2425.0,
                status = "EXPECTED",
                notes = "Preloaded Jan 2027 Payment 1 (3 cancelled tiffins)",
                dedupKey = "inc_${fatherSourceId}_2027-01_1"
            )
        )
        db.incomeDao().insertOrReplaceEntry(
            IncomeEntryEntity(
                sourceId = fatherSourceId,
                sourceName = "Father (Payment 2)",
                monthKey = "2027-01",
                expectedDateIso = "2027-02-07",
                payableTiffins = 30,
                cancelledTiffins = 4,
                tiffinPrice = 75.0,
                additionalIncome = 400.0,
                expectedAmount = 2350.0,
                status = "EXPECTED",
                notes = "Preloaded Jan 2027 Payment 2 (4 cancelled tiffins)",
                dedupKey = "inc_${fatherSourceId}_2027-01_2"
            )
        )

        // 4. Preloaded Expenses: Type A (One-Time) & Type B (Recurring)
        val expenseDefs = listOf(
            ExpenseDefinitionEntity(
                name = "Rasikbhai",
                amount = 2300.0,
                category = "Personal",
                expenseType = ExpenseType.ONE_TIME.name,
                frequency = ExpenseFrequency.ONCE.name,
                startDateIso = "2026-12-18",
                notes = "Preloaded one-time expense"
            ),
            ExpenseDefinitionEntity(
                name = "Goti",
                amount = 120.0,
                category = "Personal",
                expenseType = ExpenseType.ONE_TIME.name,
                frequency = ExpenseFrequency.ONCE.name,
                startDateIso = "2027-01-08",
                notes = "Preloaded one-time expense"
            ),
            ExpenseDefinitionEntity(
                name = "Abhay",
                amount = 350.0,
                category = "Personal",
                expenseType = ExpenseType.ONE_TIME.name,
                frequency = ExpenseFrequency.ONCE.name,
                startDateIso = "2027-01-08",
                notes = "Preloaded one-time expense"
            ),
            ExpenseDefinitionEntity(
                name = "Rishav",
                amount = 200.0,
                category = "Subscription / Dues",
                expenseType = ExpenseType.RECURRING.name,
                frequency = ExpenseFrequency.EVERY_N_DAYS.name,
                intervalDays = 10,
                startDateIso = "2026-12-05",
                notes = "Every 10 days"
            ),
            ExpenseDefinitionEntity(
                name = "Canteen",
                amount = 20.0,
                category = "Food",
                expenseType = ExpenseType.RECURRING.name,
                frequency = ExpenseFrequency.DAILY.name,
                intervalDays = 1,
                startDateIso = "2026-12-02",
                notes = "Every day"
            ),
            ExpenseDefinitionEntity(
                name = "Masi",
                amount = 75.0,
                category = "Household",
                expenseType = ExpenseType.RECURRING.name,
                frequency = ExpenseFrequency.EVERY_N_DAYS.name,
                intervalDays = 10,
                startDateIso = "2026-12-05",
                notes = "Every 10 days"
            ),
            ExpenseDefinitionEntity(
                name = "Household Expense",
                amount = 300.0,
                category = "Household",
                expenseType = ExpenseType.RECURRING.name,
                frequency = ExpenseFrequency.MONTHLY_ON_DAY.name,
                dayOfMonth = 15,
                startDateIso = "2026-12-02",
                notes = "15th of every month"
            ),
            ExpenseDefinitionEntity(
                name = "Xerox",
                amount = 200.0,
                category = "Study / Work",
                expenseType = ExpenseType.RECURRING.name,
                frequency = ExpenseFrequency.MONTHLY_ON_DAY.name,
                dayOfMonth = 20,
                startDateIso = "2026-12-02",
                notes = "Every month"
            )
        )

        val savedDefs = expenseDefs.map { def ->
            val id = db.expenseDao().insertDefinition(def)
            def.copy(id = id)
        }

        // Generate occurrences for Dec 2026 and Jan 2027
        listOf("2026-12", "2027-01").forEach { mk ->
            savedDefs.forEach { def ->
                val occurrences = FinancialRuleEngine.generateExpenseOccurrencesForMonth(def, mk)
                occurrences.forEach { occ ->
                    db.expenseDao().insertOccurrenceIgnore(occ)
                }
            }
        }

        // 5. Compute and store snapshots for Dec 2026 & Jan 2027
        listOf("2026-12", "2027-01").forEach { mk ->
            val incomes = db.incomeDao().getEntriesForMonth(mk)
            val expenses = db.expenseDao().getOccurrencesForMonth(mk)
            val totalIncome = incomes.sumOf { it.expectedAmount }
            val actualReceived = incomes.sumOf { it.actualReceivedAmount ?: 0.0 }
            val totalExp = expenses.filter { it.status != "CANCELLED" }.sumOf { it.amountDue }
            val paidExp = expenses.sumOf { it.amountPaid }
            val pendingExp = (totalExp - paidExp).coerceAtLeast(0.0)
            val cancelledTiffins = incomes.sumOf { it.cancelledTiffins }
            val calc = FinancialRuleEngine.calculateSavings(
                totalIncome = totalIncome,
                totalExpenses = totalExp,
                ruleSet = defaultRuleSet,
                monthKey = mk,
                cancelledTiffins = cancelledTiffins
            )
            val (start, end) = DateUtils.financialPeriodForMonth(mk)
            db.snapshotDao().insertOrReplaceSnapshot(
                MonthlySnapshotEntity(
                    monthKey = mk,
                    periodStartIso = DateUtils.toIso(start),
                    periodEndIso = DateUtils.toIso(end),
                    expectedIncome = totalIncome,
                    actualReceivedIncome = actualReceived,
                    totalExpenses = totalExp,
                    paidExpenses = paidExp,
                    pendingExpenses = pendingExp,
                    cancelledTiffins = cancelledTiffins,
                    remainingBalance = calc.remainingBalance,
                    deficitAmount = calc.deficitAmount,
                    basicSavings = calc.basicSavings,
                    adjustmentTransferToSavings = calc.adjustmentTransferToSavings,
                    overflowTransferToSavings = calc.overflowTransferToSavings,
                    manualTransferToSavings = 0.0,
                    finalSavings = calc.finalSavings,
                    allocatedExtraBudget = calc.allocatedExtraBudget,
                    actualExtraSpending = 0.0,
                    protectedReserve = calc.protectedReserve,
                    freelySpendableBudget = calc.freelySpendableBudget,
                    appliedRuleVersion = defaultRuleSet.versionNumber,
                    isLocked = false,
                    updatedAtIso = "2026-12-02"
                )
            )
        }

                // 6. Seed 7 configurable Notification rules
                defaultNotificationConfigs().forEach { db.notificationAndWalletDao().insertOrReplaceConfig(it) }
                seededFresh = true
            }
            if (seededFresh) {
                settingsDataStore?.markSeeded()
            }
        }
    }

    suspend fun resetAndReseedDefaults(db: DhamuDatabase, settingsDataStore: SettingsDataStore? = null) {
        seedMutex.withLock {
            db.withTransaction {
                db.clearAllTables()
            }
        }
        seedInitialDataIfEmpty(db, settingsDataStore)
    }

    private fun defaultNotificationConfigs(): List<NotificationConfigEntity> = listOf(
        NotificationConfigEntity(typeId = NotificationType.UPCOMING_INCOME.id, title = "Upcoming Income Dates", hour = 9, minute = 0, daysBefore = 3),
        NotificationConfigEntity(typeId = NotificationType.UPCOMING_EXPENSE.id, title = "Upcoming Expense Payments", hour = 9, minute = 30, daysBefore = 3),
        NotificationConfigEntity(typeId = NotificationType.OVERDUE_PAYMENT.id, title = "Overdue Payment Alerts", hour = 10, minute = 0, daysBefore = 0),
        NotificationConfigEntity(typeId = NotificationType.RECURRING_EXPENSE.id, title = "Recurring Expense Reminders", hour = 8, minute = 30, daysBefore = 0),
        NotificationConfigEntity(typeId = NotificationType.MONTHLY_REPORT.id, title = "Monthly Report Generation", hour = 20, minute = 0, daysBefore = 0),
        NotificationConfigEntity(typeId = NotificationType.SAVINGS_MILESTONE.id, title = "Savings Milestones", hour = 19, minute = 0, daysBefore = 0),
        NotificationConfigEntity(typeId = NotificationType.EXTRA_BUDGET_LIMIT.id, title = "Extra Expense Budget Limits", hour = 18, minute = 0, daysBefore = 0)
    )
}

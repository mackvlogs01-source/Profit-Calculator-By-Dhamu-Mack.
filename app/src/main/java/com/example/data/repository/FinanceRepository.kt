package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.CancelledTiffinLogEntity
import com.example.data.local.CustomRuleEntity
import com.example.data.local.DatabaseSeeder
import com.example.data.local.DhamuDatabase
import com.example.data.local.ExpectedPaymentEntity
import com.example.data.local.ExpenseDefinitionEntity
import com.example.data.local.ExpenseOccurrenceEntity
import com.example.data.local.ExtraBudgetActionEntity
import com.example.data.local.ExtraExpenseEntity
import com.example.data.local.FinancialRuleSetEntity
import com.example.data.local.IncomeEntryEntity
import com.example.data.local.IncomeSourceEntity
import com.example.data.local.MonthlySnapshotEntity
import com.example.data.local.NotificationConfigEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.WalletBalanceEntity
import com.example.domain.engine.FinancialRuleEngine
import com.example.domain.engine.RuleValidationResult
import com.example.domain.model.DateUtils
import com.example.domain.model.ExpectedPaymentFrequency
import com.example.domain.model.ExpectedPaymentStatus
import com.example.domain.model.ExpectedPaymentType
import com.example.domain.model.ExpenseCategories
import com.example.domain.model.ExpenseStatus
import com.example.domain.model.ExpenseType
import com.example.domain.model.IstClockUtils
import com.example.domain.model.RuleScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.YearMonth

class FinanceRepository(
    private val db: DhamuDatabase,
    private val settingsDataStore: SettingsDataStore? = null
) {
    private val monthMutex = Mutex()

    val allRuleSets: Flow<List<FinancialRuleSetEntity>> = db.ruleSetDao().observeAllRuleSets()
    val customRules: Flow<List<CustomRuleEntity>> = db.customRuleDao().observeAll()
    val incomeSources: Flow<List<IncomeSourceEntity>> = db.incomeDao().observeSources()
    val allIncomeEntries: Flow<List<IncomeEntryEntity>> = db.incomeDao().observeAllEntries()
    val allCancelledLogs: Flow<List<CancelledTiffinLogEntity>> = db.incomeDao().observeAllCancelledLogs()
    val expenseDefinitions: Flow<List<ExpenseDefinitionEntity>> = db.expenseDao().observeDefinitions()
    val allExpenseOccurrences: Flow<List<ExpenseOccurrenceEntity>> = db.expenseDao().observeAllOccurrences()
    val allExtraExpenses: Flow<List<ExtraExpenseEntity>> = db.extraExpenseDao().observeAllExtraExpenses()
    val allExtraActions: Flow<List<ExtraBudgetActionEntity>> = db.extraExpenseDao().observeAllActions()
    val allSnapshots: Flow<List<MonthlySnapshotEntity>> = db.snapshotDao().observeAllSnapshots()
    val notificationConfigs: Flow<List<NotificationConfigEntity>> = db.notificationAndWalletDao().observeNotificationConfigs()
    val walletBalance: Flow<WalletBalanceEntity?> = db.notificationAndWalletDao().observeWalletBalance()
    val expectedPayments: Flow<List<ExpectedPaymentEntity>> = db.expectedPaymentDao().observeAll()

    fun observeIncomeEntriesForMonth(monthKey: String): Flow<List<IncomeEntryEntity>> =
        db.incomeDao().observeEntriesForMonth(monthKey)

    fun observeCancelledLogsForMonth(monthKey: String): Flow<List<CancelledTiffinLogEntity>> =
        db.incomeDao().observeCancelledLogsForMonth(monthKey)

    fun observeExpensesForMonth(monthKey: String): Flow<List<ExpenseOccurrenceEntity>> =
        db.expenseDao().observeOccurrencesForMonth(monthKey)

    fun observeExtraExpensesForMonth(monthKey: String): Flow<List<ExtraExpenseEntity>> =
        db.extraExpenseDao().observeExtraExpensesForMonth(monthKey)

    fun observeSnapshot(monthKey: String): Flow<MonthlySnapshotEntity?> =
        db.snapshotDao().observeSnapshot(monthKey)

    suspend fun ensureSeeded() {
        DatabaseSeeder.seedInitialDataIfEmpty(db, settingsDataStore)
    }

    /**
     * Ensures income & expense occurrences exist for [monthKey] if it hasn't been populated yet,
     * and computes/updates the monthly snapshot using the applicable rule version atomically.
     */
    suspend fun ensureAndRecalculateMonth(monthKey: String, forceRecalculateLocked: Boolean = false) {
        ensureSeeded()
        monthMutex.withLock {
            db.withTransaction {
                ensureAndRecalculateMonthInternal(monthKey, forceRecalculateLocked)
            }
        }
    }

    suspend fun syncScheduleAndRecalculateUnlocked() {
        ensureSeeded()
        monthMutex.withLock {
            db.withTransaction {
                val todayIso = DateUtils.toIso(IstClockUtils.todayIst())
                db.expenseDao().deleteCanteenDefinitions()
                db.expenseDao().deletePendingCanteenFuture(todayIso)

                val allMonths = (db.snapshotDao().getAllSnapshots().map { it.monthKey } + listOf("2026-12", "2027-01"))
                    .distinct()
                    .sorted()
                allMonths.forEach { mk ->
                    val existingSnap = db.snapshotDao().getSnapshot(mk)
                    if (existingSnap == null || !existingSnap.isLocked) {
                        ensureAndRecalculateMonthInternal(mk, forceRecalculateLocked = false)
                    }
                }
            }
        }
    }

    private suspend fun ensureAndRecalculateMonthInternal(monthKey: String, forceRecalculateLocked: Boolean) {
        val ruleSet = resolveRuleSetForMonth(monthKey)
        val customRulesList = db.customRuleDao().getAll()
        val sources = db.incomeDao().getSources()

        // Generate missing income entries for active sources without duplicating,
        // and sync unreceived tiffin cycle entries off legacy 7th dates to 17th & 27th
        val existingIncome = db.incomeDao().getEntriesForMonth(monthKey)
        if (existingIncome.isEmpty()) {
            sources.filter { it.isActive }.forEach { src ->
                val generated = FinancialRuleEngine.generateIncomeEntriesForMonth(src, monthKey, ruleSet)
                generated.forEach { entry ->
                    db.incomeDao().insertEntryIgnore(entry)
                }
            }
        } else {
            val ym = DateUtils.parseMonthKey(monthKey)
            val sourcesById = sources.associateBy { it.id }
            existingIncome.forEach { entry ->
                if (entry.payableTiffins > 0 &&
                    entry.status != "RECEIVED" &&
                    entry.status != "CANCELLED" &&
                    !entry.isOverride &&
                    entry.expectedDateIso.endsWith("-07")
                ) {
                    val src = sourcesById[entry.sourceId]
                    val rawD1 = if (src != null && src.isTiffinBased && src.paymentDay1 != 7 && src.paymentDay2 != 7) {
                        src.paymentDay1
                    } else ruleSet.paymentDay1
                    val rawD2 = if (src != null && src.isTiffinBased && src.paymentDay1 != 7 && src.paymentDay2 != 7) {
                        src.paymentDay2
                    } else ruleSet.paymentDay2
                    val sortedDays = listOf(
                        rawD1.coerceIn(1, ym.lengthOfMonth()),
                        rawD2.coerceIn(1, ym.lengthOfMonth())
                    ).sorted()
                    val targetDay = if (entry.dedupKey.endsWith("_1") || entry.sourceName.contains("Payment 1")) {
                        sortedDays[0]
                    } else {
                        sortedDays[1]
                    }
                    val targetIso = DateUtils.toIso(ym.atDay(targetDay))
                    if (targetIso != entry.expectedDateIso) {
                        db.incomeDao().updateEntry(entry.copy(expectedDateIso = targetIso))
                    }
                }
            }
        }

        // Generate missing expense occurrences for active non-Canteen definitions without duplicating
        val defs = db.expenseDao().getDefinitions()
        defs.filter {
            !it.isPaused &&
                !(it.expenseType == ExpenseType.RECURRING.name && ExpenseCategories.isBlockedCanteen(it.name, it.category))
        }.forEach { def ->
            val generated = FinancialRuleEngine.generateExpenseOccurrencesForMonth(def, monthKey)
            generated.forEach { occ ->
                db.expenseDao().insertOccurrenceIgnore(occ)
            }
        }

        recalculateSnapshotInternal(monthKey, ruleSet, customRulesList, forceRecalculateLocked)
    }

    suspend fun resolveRuleSetForMonth(monthKey: String): FinancialRuleSetEntity {
        val existingSnapshot = db.snapshotDao().getSnapshot(monthKey)
        if (existingSnapshot != null && existingSnapshot.isLocked) {
            db.ruleSetDao().getByVersion(existingSnapshot.appliedRuleVersion)?.let { return it }
        }
        val allSets = db.ruleSetDao().getAllRuleSets()
        val matching = allSets.firstOrNull {
            FinancialRuleEngine.isRuleApplicableToMonth(it.effectiveFromMonth, it.applyScope, monthKey)
        }
        return matching ?: db.ruleSetDao().getActiveRuleSet() ?: FinancialRuleSetEntity(
            versionNumber = 1,
            effectiveFromMonth = "2026-12",
            applyScope = RuleScope.ALL_MONTHS.name,
            createdAtIso = DateUtils.toIso(LocalDate.now())
        )
    }

    suspend fun recalculateSnapshot(monthKey: String, forceRecalculate: Boolean = true) {
        monthMutex.withLock {
            db.withTransaction {
                val ruleSet = resolveRuleSetForMonth(monthKey)
                val custom = db.customRuleDao().getAll()
                recalculateSnapshotInternal(monthKey, ruleSet, custom, forceRecalculate)
            }
        }
    }

    private suspend fun recalculateSnapshotInternal(
        monthKey: String,
        ruleSet: FinancialRuleSetEntity,
        customRulesList: List<CustomRuleEntity>,
        forceRecalculateLocked: Boolean
    ) {
        val existingSnapshot = db.snapshotDao().getSnapshot(monthKey)
        if (existingSnapshot != null && existingSnapshot.isLocked && !forceRecalculateLocked) {
            return
        }

        val incomes = db.incomeDao().getEntriesForMonth(monthKey)
        val expenses = db.expenseDao().getOccurrencesForMonth(monthKey)
        val extraExpenses = db.extraExpenseDao().getExtraExpensesForMonth(monthKey)
        val extraActions = db.extraExpenseDao().getActionsForMonth(monthKey)
        val prevSnapshot = db.snapshotDao().getSnapshot(
            DateUtils.monthKey(DateUtils.parseMonthKey(monthKey).minusMonths(1))
        )

        val totalExpectedIncome = incomes.filter { it.status != "CANCELLED" }.sumOf {
            if (it.isOverride && it.actualReceivedAmount != null) it.actualReceivedAmount else it.expectedAmount
        }
        val totalActualReceived = incomes.sumOf { it.actualReceivedAmount ?: 0.0 }
        val activeExpenses = expenses.filter { it.status != ExpenseStatus.CANCELLED.name }
        val totalExpenses = activeExpenses.sumOf { it.amountDue }
        val paidExpenses = activeExpenses.sumOf { it.amountPaid }
        val pendingExpenses = (totalExpenses - paidExpenses).coerceAtLeast(0.0)
        val cancelledLogsCount = db.incomeDao().getCancelledLogsForMonth(monthKey).sumOf { it.cancelledCount }
        val entryCancelledCount = incomes.sumOf { it.cancelledTiffins }
        val totalCancelled = maxOf(entryCancelledCount, cancelledLogsCount)

        val calc = FinancialRuleEngine.calculateSavings(
            totalIncome = totalExpectedIncome,
            totalExpenses = totalExpenses,
            ruleSet = ruleSet,
            customRules = customRulesList,
            monthKey = monthKey,
            cancelledTiffins = totalCancelled
        )

        val manualToSavings = extraActions.filter { it.actionType == "TRANSFER_TO_SAVINGS" }.sumOf { it.amount }
        val manualCarryForwardOut = extraActions.filter { it.actionType == "CARRY_FORWARD_NEXT_MONTH" }.sumOf { it.amount }
        val carriedIn = prevSnapshot?.carriedForwardExtraOut ?: 0.0
        val actualExtraSpent = extraExpenses.sumOf { it.amount }

        val effectiveAllocatedExtra = (calc.allocatedExtraBudget + carriedIn - manualToSavings - manualCarryForwardOut)
            .coerceAtLeast(0.0)
        val effectiveFinalSavings = calc.finalSavings + manualToSavings
        val effectiveProtected = minOf(calc.protectedReserve, effectiveAllocatedExtra)
        val effectiveFreelySpendable = (effectiveAllocatedExtra - effectiveProtected).coerceAtLeast(0.0)

        val (periodStart, periodEnd) = DateUtils.financialPeriodForMonth(monthKey)
        db.snapshotDao().insertOrReplaceSnapshot(
            MonthlySnapshotEntity(
                monthKey = monthKey,
                periodStartIso = DateUtils.toIso(periodStart),
                periodEndIso = DateUtils.toIso(periodEnd),
                expectedIncome = totalExpectedIncome,
                actualReceivedIncome = totalActualReceived,
                totalExpenses = totalExpenses,
                paidExpenses = paidExpenses,
                pendingExpenses = pendingExpenses,
                cancelledTiffins = totalCancelled,
                remainingBalance = calc.remainingBalance,
                deficitAmount = calc.deficitAmount,
                basicSavings = calc.basicSavings,
                adjustmentTransferToSavings = calc.adjustmentTransferToSavings,
                overflowTransferToSavings = calc.overflowTransferToSavings,
                manualTransferToSavings = manualToSavings,
                finalSavings = effectiveFinalSavings,
                allocatedExtraBudget = effectiveAllocatedExtra,
                actualExtraSpending = actualExtraSpent,
                protectedReserve = effectiveProtected,
                freelySpendableBudget = effectiveFreelySpendable,
                carriedForwardExtraIn = carriedIn,
                carriedForwardExtraOut = manualCarryForwardOut,
                appliedRuleVersion = ruleSet.versionNumber,
                isLocked = existingSnapshot?.isLocked ?: false,
                updatedAtIso = DateUtils.toIso(LocalDate.now())
            )
        )
    }

    // ---- Income Operations ----

    suspend fun saveIncomeSource(source: IncomeSourceEntity, currentMonthKey: String): Long {
        val id = db.incomeDao().insertSource(source)
        val saved = source.copy(id = id)
        if (saved.isActive) {
            val ruleSet = resolveRuleSetForMonth(currentMonthKey)
            val generated = FinancialRuleEngine.generateIncomeEntriesForMonth(saved, currentMonthKey, ruleSet)
            generated.forEach { db.incomeDao().insertEntryIgnore(it) }
        }
        recalculateSnapshot(currentMonthKey)
        return id
    }

    suspend fun deleteIncomeSource(sourceId: Long, currentMonthKey: String) {
        db.incomeDao().deleteEntriesForSourceAndMonth(sourceId, currentMonthKey)
        db.incomeDao().deleteSourceById(sourceId)
        recalculateSnapshot(currentMonthKey)
    }

    suspend fun saveIncomeEntry(entry: IncomeEntryEntity) {
        db.incomeDao().insertOrReplaceEntry(entry)
        recalculateSnapshot(entry.monthKey)
    }

    suspend fun updateIncomeEntry(entry: IncomeEntryEntity) {
        db.incomeDao().updateEntry(entry)
        recalculateSnapshot(entry.monthKey)
    }

    suspend fun deleteIncomeEntry(entry: IncomeEntryEntity) {
        db.incomeDao().deleteEntryById(entry.id)
        recalculateSnapshot(entry.monthKey)
    }

    suspend fun updateCancelledTiffinsForMonth(monthKey: String, newTotalCancelled: Int) {
        val ruleSet = resolveRuleSetForMonth(monthKey)
        val entries = db.incomeDao().getEntriesForMonth(monthKey)
            .filter { it.payableTiffins > 0 }
        if (entries.isNotEmpty()) {
            val c1 = kotlin.math.floor(newTotalCancelled / 2.0).toInt()
            val c2 = newTotalCancelled - c1
            entries.forEachIndexed { idx, entry ->
                val cancelled = if (entries.size == 1) newTotalCancelled else if (idx == 0) c1 else c2
                val newAmt = FinancialRuleEngine.calculateTiffinIncome(
                    payableTiffins = entry.payableTiffins,
                    cancelledTiffins = cancelled,
                    tiffinPrice = ruleSet.tiffinPrice,
                    additionalIncome = entry.additionalIncome
                )
                db.incomeDao().updateEntry(
                    entry.copy(
                        cancelledTiffins = cancelled,
                        expectedAmount = newAmt
                    )
                )
            }
        }
        recalculateSnapshot(monthKey)
    }

    suspend fun addCancelledTiffinDateLog(log: CancelledTiffinLogEntity) {
        db.incomeDao().insertCancelledLog(log)
        val totalLogs = db.incomeDao().getCancelledLogsForMonth(log.monthKey).sumOf { it.cancelledCount }
        val currentEntryTotal = db.incomeDao().getEntriesForMonth(log.monthKey).sumOf { it.cancelledTiffins }
        if (totalLogs > currentEntryTotal) {
            updateCancelledTiffinsForMonth(log.monthKey, totalLogs)
        } else {
            recalculateSnapshot(log.monthKey)
        }
    }

    suspend fun deleteCancelledTiffinDateLog(log: CancelledTiffinLogEntity) {
        db.incomeDao().deleteCancelledLogById(log.id)
        recalculateSnapshot(log.monthKey)
    }

    // ---- Expense Operations ----

    suspend fun saveExpenseDefinition(def: ExpenseDefinitionEntity, currentMonthKey: String): Long {
        if (def.expenseType == ExpenseType.RECURRING.name &&
            ExpenseCategories.isBlockedCanteen(def.name, def.category)
        ) {
            return -1L
        }
        val id = db.expenseDao().insertDefinition(def)
        val saved = def.copy(id = id)
        db.expenseDao().deletePendingForDefinition(id)
        if (!saved.isPaused) {
            val occs = FinancialRuleEngine.generateExpenseOccurrencesForMonth(saved, currentMonthKey)
            occs.forEach { db.expenseDao().insertOccurrenceIgnore(it) }
        }
        recalculateSnapshot(currentMonthKey)
        return id
    }

    suspend fun togglePauseExpenseDefinition(def: ExpenseDefinitionEntity, currentMonthKey: String) {
        val updated = def.copy(isPaused = !def.isPaused)
        db.expenseDao().updateDefinition(updated)
        if (updated.isPaused) {
            db.expenseDao().deletePendingForDefinition(updated.id)
        } else {
            val occs = FinancialRuleEngine.generateExpenseOccurrencesForMonth(updated, currentMonthKey)
            occs.forEach { db.expenseDao().insertOccurrenceIgnore(it) }
        }
        recalculateSnapshot(currentMonthKey)
    }

    suspend fun deleteExpenseDefinition(defId: Long, currentMonthKey: String) {
        db.expenseDao().deletePendingForDefinition(defId)
        db.expenseDao().deleteDefinitionById(defId)
        recalculateSnapshot(currentMonthKey)
    }

    suspend fun updateExpenseOccurrence(occ: ExpenseOccurrenceEntity) {
        db.expenseDao().updateOccurrence(occ)
        recalculateSnapshot(occ.monthKey)
    }

    suspend fun deleteExpenseOccurrence(occ: ExpenseOccurrenceEntity) {
        db.expenseDao().deleteOccurrenceById(occ.id)
        recalculateSnapshot(occ.monthKey)
    }

    suspend fun carryForwardUnpaidExpenses(fromMonthKey: String, toMonthKey: String) {
        val unpaid = db.expenseDao().getOccurrencesForMonth(fromMonthKey).filter {
            it.status in listOf(ExpenseStatus.PENDING.name, ExpenseStatus.PARTIAL.name, ExpenseStatus.OVERDUE.name)
        }
        unpaid.forEach { occ ->
            val remainingDue = (occ.amountDue - occ.amountPaid).coerceAtLeast(0.0)
            if (remainingDue > 0.0) {
                db.expenseDao().updateOccurrence(
                    occ.copy(
                        monthKey = toMonthKey,
                        amountDue = remainingDue,
                        amountPaid = 0.0,
                        isCarriedForward = true,
                        status = ExpenseStatus.OVERDUE.name
                    )
                )
            }
        }
        recalculateSnapshot(fromMonthKey)
        recalculateSnapshot(toMonthKey)
    }

    // ---- Extra Expenses & Budget Actions ----

    suspend fun addExtraExpense(item: ExtraExpenseEntity) {
        db.extraExpenseDao().insertExtraExpense(item)
        recalculateSnapshot(item.monthKey)
    }

    suspend fun deleteExtraExpense(item: ExtraExpenseEntity) {
        db.extraExpenseDao().deleteExtraExpenseById(item.id)
        recalculateSnapshot(item.monthKey)
    }

    suspend fun recordExtraBudgetAction(action: ExtraBudgetActionEntity) {
        db.extraExpenseDao().insertAction(action)
        recalculateSnapshot(action.monthKey)
    }

    // ---- Rules & Settings Operations ----

    suspend fun saveNewRuleSetVersion(
        newRuleSet: FinancialRuleSetEntity,
        recalculateHistoricalReports: Boolean
    ): RuleValidationResult {
        val validation = FinancialRuleEngine.validateRuleSet(newRuleSet)
        if (!validation.isValid) return validation

        val maxVer = db.ruleSetDao().getAllRuleSets().maxOfOrNull { it.versionNumber } ?: 0
        db.ruleSetDao().deactivateAll()
        val versioned = newRuleSet.copy(
            id = 0,
            versionNumber = maxVer + 1,
            createdAtIso = DateUtils.toIso(LocalDate.now()),
            isActive = true
        )
        db.ruleSetDao().insertRuleSet(versioned)

        val snapshots = db.snapshotDao().getAllSnapshots()
        snapshots.forEach { snap ->
            val shouldRecalc = when (versioned.applyScope) {
                RuleScope.ALL_MONTHS.name -> recalculateHistoricalReports || !snap.isLocked
                RuleScope.SELECTED_MONTH.name -> snap.monthKey == versioned.effectiveFromMonth
                else -> snap.monthKey >= versioned.effectiveFromMonth
            }
            if (shouldRecalc) {
                val custom = db.customRuleDao().getAll()
                recalculateSnapshotInternal(snap.monthKey, versioned, custom, forceRecalculateLocked = recalculateHistoricalReports)
            }
        }
        return validation
    }

    suspend fun activateRuleSetVersion(ruleSet: FinancialRuleSetEntity, recalculateCurrentMonth: String? = null) {
        db.ruleSetDao().deactivateAll()
        db.ruleSetDao().updateRuleSet(ruleSet.copy(isActive = true))
        if (recalculateCurrentMonth != null) {
            recalculateSnapshot(recalculateCurrentMonth, forceRecalculate = true)
        }
    }

    suspend fun saveCustomRule(rule: CustomRuleEntity, allExisting: List<CustomRuleEntity>, currentMonthKey: String): RuleValidationResult {
        val candidateList = allExisting.filter { it.id != rule.id } + rule
        val validation = FinancialRuleEngine.validateCustomRules(candidateList)
        if (!validation.isValid) return validation
        db.customRuleDao().insert(rule)
        recalculateSnapshot(currentMonthKey, forceRecalculate = false)
        return validation
    }

    suspend fun deleteCustomRule(ruleId: Long, currentMonthKey: String) {
        db.customRuleDao().deleteById(ruleId)
        recalculateSnapshot(currentMonthKey, forceRecalculate = false)
    }

    suspend fun toggleLockMonth(monthKey: String) {
        val snap = db.snapshotDao().getSnapshot(monthKey) ?: return
        db.snapshotDao().insertOrReplaceSnapshot(snap.copy(isLocked = !snap.isLocked))
    }

    // ---- Wallet & Notifications ----

    suspend fun updateWalletBalance(openingBalance: Double, adjustment: Double, note: String) {
        db.notificationAndWalletDao().insertOrReplaceWallet(
            WalletBalanceEntity(
                id = 1,
                openingCashBalance = openingBalance,
                currentCashAdjustment = adjustment,
                note = note,
                updatedAtIso = DateUtils.toIso(LocalDate.now())
            )
        )
    }

    suspend fun updateNotificationConfig(config: NotificationConfigEntity) {
        db.notificationAndWalletDao().insertOrReplaceConfig(config)
    }

    // ---- Expected Payments Management System ----

    suspend fun saveExpectedPayment(item: ExpectedPaymentEntity): Long {
        return monthMutex.withLock {
            db.withTransaction {
                val trimmedName = item.personOrName.trim()
                val targetDate = item.expectedDateIso.trim()
                if (trimmedName.isBlank() || item.amount <= 0.0) {
                    return@withTransaction -1L
                }
                val dupActive = db.expectedPaymentDao().findDuplicateActive(
                    type = item.paymentType,
                    name = trimmedName,
                    dateIso = targetDate,
                    excludeId = item.id
                )
                val dupExact = db.expectedPaymentDao().findExactDuplicate(
                    type = item.paymentType,
                    name = trimmedName,
                    dateIso = targetDate,
                    amount = item.amount,
                    excludeId = item.id
                )
                if (dupActive != null || dupExact != null) {
                    return@withTransaction -1L
                }

                val clampedPaid = item.paidAmount.coerceIn(0.0, item.amount.coerceAtLeast(0.0))
                val derivedStatus = when {
                    item.amount > 0.0 && (item.amount - clampedPaid) <= 0.01 -> ExpectedPaymentStatus.COMPLETED.name
                    clampedPaid > 0.01 -> ExpectedPaymentStatus.PARTIAL.name
                    else -> ExpectedPaymentStatus.PENDING.name
                }
                val normalized = item.copy(
                    personOrName = trimmedName,
                    amount = item.amount.coerceAtLeast(0.0),
                    paidAmount = clampedPaid,
                    expectedDateIso = targetDate,
                    status = derivedStatus,
                    customIntervalDays = item.customIntervalDays.coerceAtLeast(1),
                    monthKey = targetDate.take(7)
                )
                db.expectedPaymentDao().insertOrReplace(normalized)
            }
        }
    }

    suspend fun deleteExpectedPayment(id: Long) {
        monthMutex.withLock {
            db.withTransaction {
                db.expectedPaymentDao().deleteById(id)
            }
        }
    }

    suspend fun rescheduleExpectedPayment(id: Long, newDateIso: String): Boolean {
        return monthMutex.withLock {
            db.withTransaction {
                val existing = db.expectedPaymentDao().getById(id) ?: return@withTransaction false
                val dup = db.expectedPaymentDao().findDuplicateActive(
                    type = existing.paymentType,
                    name = existing.personOrName,
                    dateIso = newDateIso,
                    excludeId = existing.id
                )
                if (dup != null) {
                    return@withTransaction false
                }
                db.expectedPaymentDao().update(
                    existing.copy(
                        expectedDateIso = newDateIso,
                        monthKey = newDateIso.take(7)
                    )
                )
                true
            }
        }
    }

    /**
     * Atomically marks an expected payment as partially or fully Received/Paid.
     * Creates exactly one actual IncomeEntry or ExpenseOccurrence per settlement step via unique dedupKey
     * so repeated taps or concurrent calls never duplicate transactions.
     */
    suspend fun settleExpectedPayment(
        paymentId: Long,
        paymentDelta: Double? = null,
        settlementDateIso: String = DateUtils.toIso(IstClockUtils.todayIst())
    ): Boolean {
        return monthMutex.withLock {
            db.withTransaction {
                val current = db.expectedPaymentDao().getById(paymentId) ?: return@withTransaction false
                if (current.status == ExpectedPaymentStatus.COMPLETED.name) {
                    return@withTransaction false
                }
                val remaining = (current.amount - current.paidAmount).coerceAtLeast(0.0)
                if (remaining <= 0.01) {
                    return@withTransaction false
                }
                val delta = (paymentDelta ?: remaining).coerceIn(0.0, remaining)
                if (delta <= 0.01) {
                    return@withTransaction false
                }

                val newPaid = (current.paidAmount + delta).coerceAtMost(current.amount)
                val isNowComplete = (current.amount - newPaid) <= 0.01
                val nextStep = current.settlementCount + 1
                val dedupKey = "exp_settle_${current.id}_step_$nextStep"
                val targetMonthKey = settlementDateIso.take(7)

                val insertedRowId: Long = if (current.paymentType == ExpectedPaymentType.EXPECTED_INCOME.name) {
                    db.incomeDao().insertEntryIgnore(
                        IncomeEntryEntity(
                            sourceId = 0L,
                            sourceName = if (isNowComplete && nextStep == 1) {
                                current.personOrName
                            } else {
                                "${current.personOrName} (Part #$nextStep)"
                            },
                            monthKey = targetMonthKey,
                            expectedDateIso = current.expectedDateIso,
                            receivedDateIso = settlementDateIso,
                            expectedAmount = delta,
                            actualReceivedAmount = delta,
                            status = "RECEIVED",
                            notes = current.notes,
                            dedupKey = dedupKey
                        )
                    )
                } else {
                    db.expenseDao().insertOccurrenceIgnore(
                        ExpenseOccurrenceEntity(
                            definitionId = 0L,
                            title = if (isNowComplete && nextStep == 1) {
                                current.personOrName
                            } else {
                                "${current.personOrName} (Part #$nextStep)"
                            },
                            category = "Expected Payment",
                            expenseType = if (current.frequency == ExpectedPaymentFrequency.ONE_TIME.name) "ONE_TIME" else "RECURRING",
                            monthKey = targetMonthKey,
                            originalMonthKey = current.monthKey,
                            dueDateIso = current.expectedDateIso,
                            amountDue = delta,
                            amountPaid = delta,
                            status = ExpenseStatus.PAID.name,
                            paidDateIso = settlementDateIso,
                            notes = current.notes,
                            dedupKey = dedupKey
                        )
                    )
                }

                // If dedupKey already existed (-1L), abort without mutating expected payment or duplicating
                if (insertedRowId == -1L) {
                    return@withTransaction false
                }

                db.expectedPaymentDao().update(
                    current.copy(
                        paidAmount = if (isNowComplete) current.amount else newPaid,
                        status = if (isNowComplete) ExpectedPaymentStatus.COMPLETED.name else ExpectedPaymentStatus.PARTIAL.name,
                        completedAtIso = if (isNowComplete) settlementDateIso else null,
                        settlementCount = nextStep
                    )
                )

                // If recurring & now completed, schedule next cycle cleanly without duplicating
                if (isNowComplete && current.frequency != ExpectedPaymentFrequency.ONE_TIME.name) {
                    val nextDateIso = FinancialRuleEngine.advanceExpectedDate(
                        currentDateIso = current.expectedDateIso,
                        frequency = current.frequency,
                        customIntervalDays = current.customIntervalDays
                    )
                    val existingNext = db.expectedPaymentDao().findMatchingPending(
                        type = current.paymentType,
                        name = current.personOrName,
                        dateIso = nextDateIso
                    )
                    if (existingNext == null) {
                        db.expectedPaymentDao().insertOrReplace(
                            ExpectedPaymentEntity(
                                id = 0L,
                                paymentType = current.paymentType,
                                personOrName = current.personOrName,
                                amount = current.amount,
                                paidAmount = 0.0,
                                expectedDateIso = nextDateIso,
                                frequency = current.frequency,
                                customIntervalDays = current.customIntervalDays,
                                status = ExpectedPaymentStatus.PENDING.name,
                                notes = current.notes,
                                completedAtIso = null,
                                settlementCount = 0,
                                monthKey = nextDateIso.take(7),
                                createdAtIso = settlementDateIso
                            )
                        )
                    }
                }

                val ruleSet = resolveRuleSetForMonth(targetMonthKey)
                val custom = db.customRuleDao().getAll()
                recalculateSnapshotInternal(targetMonthKey, ruleSet, custom, forceRecalculateLocked = false)
                true
            }
        }
    }
}

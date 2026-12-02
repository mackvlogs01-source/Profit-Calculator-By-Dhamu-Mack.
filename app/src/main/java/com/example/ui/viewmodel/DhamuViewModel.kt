package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.DhamuBudgetApp
import com.example.data.local.CancelledTiffinLogEntity
import com.example.data.local.CustomRuleEntity
import com.example.data.local.DatabaseSeeder
import com.example.data.local.ExpenseDefinitionEntity
import com.example.data.local.ExpenseOccurrenceEntity
import com.example.data.local.ExtraBudgetActionEntity
import com.example.data.local.ExtraExpenseEntity
import com.example.data.local.FinancialRuleSetEntity
import com.example.data.local.IncomeEntryEntity
import com.example.data.local.IncomeSourceEntity
import com.example.data.local.MonthlySnapshotEntity
import com.example.data.local.NotificationConfigEntity
import com.example.data.local.UserPreferences
import com.example.data.local.WalletBalanceEntity
import com.example.domain.engine.FinancialRuleEngine
import com.example.domain.engine.RuleValidationResult
import com.example.domain.engine.SavingsCalculationResult
import com.example.domain.model.AppLanguage
import com.example.domain.model.DateUtils
import com.example.domain.model.ExpenseStatus
import com.example.domain.model.ThemeMode
import com.example.service.BackupManager
import com.example.service.PdfReportGenerator
import com.example.service.PdfReportInput
import com.example.service.PdfReportSections
import com.example.service.ReminderNotifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

data class DashboardUiState(
    val selectedMonthKey: String = "2026-12",
    val currentSnapshot: MonthlySnapshotEntity? = null,
    val previousSnapshot: MonthlySnapshotEntity? = null,
    val allSnapshots: List<MonthlySnapshotEntity> = emptyList(),
    val cumulativeSavings: Double = 0.0,
    val walletBalance: WalletBalanceEntity = WalletBalanceEntity(),
    val incomeEntries: List<IncomeEntryEntity> = emptyList(),
    val incomeSources: List<IncomeSourceEntity> = emptyList(),
    val cancelledLogs: List<CancelledTiffinLogEntity> = emptyList(),
    val expenseDefinitions: List<ExpenseDefinitionEntity> = emptyList(),
    val expenseOccurrences: List<ExpenseOccurrenceEntity> = emptyList(),
    val extraExpenses: List<ExtraExpenseEntity> = emptyList(),
    val extraActions: List<ExtraBudgetActionEntity> = emptyList(),
    val activeRuleSet: FinancialRuleSetEntity = FinancialRuleSetEntity(
        versionNumber = 1,
        effectiveFromMonth = "2026-12",
        applyScope = "ALL_MONTHS",
        createdAtIso = "2026-12-02"
    ),
    val ruleSetHistory: List<FinancialRuleSetEntity> = emptyList(),
    val customRules: List<CustomRuleEntity> = emptyList(),
    val notificationConfigs: List<NotificationConfigEntity> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val liveSavingsBreakdown: SavingsCalculationResult? = null
)

data class PdfPreviewState(
    val isGenerating: Boolean = false,
    val generatedFile: File? = null,
    val previewPages: List<Bitmap> = emptyList(),
    val statusMessage: String? = null
)

class DhamuViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DhamuBudgetApp
    private val db = app.database
    private val repo = app.repository
    private val prefsStore = app.settingsDataStore

    private val _selectedMonthKey = MutableStateFlow("2026-12")
    val selectedMonthKey: StateFlow<String> = _selectedMonthKey.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isUnlocked = MutableStateFlow(true)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _pdfState = MutableStateFlow(PdfPreviewState())
    val pdfState: StateFlow<PdfPreviewState> = _pdfState.asStateFlow()

    private var lockCheckedOnce = false

    init {
        viewModelScope.launch {
            repo.ensureSeeded()
            repo.ensureAndRecalculateMonth("2026-12")
            repo.ensureAndRecalculateMonth("2027-01")
            prefsStore.preferences.collect { prefs ->
                if (!lockCheckedOnce) {
                    lockCheckedOnce = true
                    if (prefs.pinEnabled) {
                        _isUnlocked.value = false
                    }
                    _selectedMonthKey.value = prefs.defaultStartMonth
                }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val monthScopedIncome = _selectedMonthKey.flatMapLatest { repo.observeIncomeEntriesForMonth(it) }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val monthScopedCancelled = _selectedMonthKey.flatMapLatest { repo.observeCancelledLogsForMonth(it) }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val monthScopedExpenses = _selectedMonthKey.flatMapLatest { repo.observeExpensesForMonth(it) }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val monthScopedExtra = _selectedMonthKey.flatMapLatest { repo.observeExtraExpensesForMonth(it) }

    val uiState: StateFlow<DashboardUiState> = combine(
        _selectedMonthKey,
        repo.allSnapshots,
        monthScopedIncome,
        repo.incomeSources,
        monthScopedCancelled,
        monthScopedExpenses,
        repo.expenseDefinitions,
        monthScopedExtra,
        repo.allExtraActions,
        repo.allRuleSets,
        repo.customRules,
        repo.notificationConfigs,
        repo.walletBalance,
        prefsStore.preferences
    ) { arr ->
        val monthKey = arr[0] as String
        @Suppress("UNCHECKED_CAST")
        val snapshots = arr[1] as List<MonthlySnapshotEntity>
        @Suppress("UNCHECKED_CAST")
        val incomes = arr[2] as List<IncomeEntryEntity>
        @Suppress("UNCHECKED_CAST")
        val sources = arr[3] as List<IncomeSourceEntity>
        @Suppress("UNCHECKED_CAST")
        val cancelledLogs = arr[4] as List<CancelledTiffinLogEntity>
        @Suppress("UNCHECKED_CAST")
        val expenses = arr[5] as List<ExpenseOccurrenceEntity>
        @Suppress("UNCHECKED_CAST")
        val expenseDefs = arr[6] as List<ExpenseDefinitionEntity>
        @Suppress("UNCHECKED_CAST")
        val extraExpenses = arr[7] as List<ExtraExpenseEntity>
        @Suppress("UNCHECKED_CAST")
        val extraActions = arr[8] as List<ExtraBudgetActionEntity>
        @Suppress("UNCHECKED_CAST")
        val ruleSets = arr[9] as List<FinancialRuleSetEntity>
        @Suppress("UNCHECKED_CAST")
        val customRules = arr[10] as List<CustomRuleEntity>
        @Suppress("UNCHECKED_CAST")
        val notifs = arr[11] as List<NotificationConfigEntity>
        val wallet = (arr[12] as? WalletBalanceEntity) ?: WalletBalanceEntity()
        val prefs = arr[13] as UserPreferences

        val currentSnap = snapshots.firstOrNull { it.monthKey == monthKey }
        val prevMonthKey = DateUtils.monthKey(DateUtils.parseMonthKey(monthKey).minusMonths(1))
        val prevSnap = snapshots.firstOrNull { it.monthKey == prevMonthKey }
        val activeRule = ruleSets.firstOrNull { it.isActive } ?: ruleSets.firstOrNull() ?: FinancialRuleSetEntity(
            versionNumber = 1,
            effectiveFromMonth = "2026-12",
            applyScope = "ALL_MONTHS",
            createdAtIso = "2026-12-02"
        )
        val cumulative = snapshots.sumOf { it.finalSavings }
        val totalInc = currentSnap?.expectedIncome ?: incomes.sumOf { it.expectedAmount }
        val totalExp = currentSnap?.totalExpenses ?: expenses.filter { it.status != "CANCELLED" }.sumOf { it.amountDue }
        val liveBreakdown = FinancialRuleEngine.calculateSavings(
            totalIncome = totalInc,
            totalExpenses = totalExp,
            ruleSet = activeRule,
            customRules = customRules,
            monthKey = monthKey,
            cancelledTiffins = currentSnap?.cancelledTiffins ?: 0
        )

        DashboardUiState(
            selectedMonthKey = monthKey,
            currentSnapshot = currentSnap,
            previousSnapshot = prevSnap,
            allSnapshots = snapshots,
            cumulativeSavings = cumulative,
            walletBalance = wallet,
            incomeEntries = incomes,
            incomeSources = sources,
            cancelledLogs = cancelledLogs,
            expenseDefinitions = expenseDefs,
            expenseOccurrences = expenses,
            extraExpenses = extraExpenses,
            extraActions = extraActions,
            activeRuleSet = activeRule,
            ruleSetHistory = ruleSets,
            customRules = customRules,
            notificationConfigs = notifs,
            preferences = prefs,
            liveSavingsBreakdown = liveBreakdown
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardUiState()
    )

    val allIncomeEntriesFlow = repo.allIncomeEntries.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allExpenseOccurrencesFlow = repo.allExpenseOccurrences.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allExtraExpensesFlow = repo.allExtraExpenses.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun selectMonth(monthKey: String) {
        _selectedMonthKey.value = monthKey
        viewModelScope.launch {
            repo.ensureAndRecalculateMonth(monthKey)
        }
    }

    fun shiftMonth(delta: Long) {
        val next = DateUtils.parseMonthKey(_selectedMonthKey.value).plusMonths(delta)
        selectMonth(DateUtils.monthKey(next))
    }

    // ---- Income ----
    fun updateCancelledTiffinsCount(count: Int) {
        viewModelScope.launch {
            repo.updateCancelledTiffinsForMonth(_selectedMonthKey.value, count.coerceAtLeast(0))
            _statusMessage.value = "Updated cancelled tiffins to $count"
        }
    }

    fun addCancelledTiffinLog(sourceId: Long, dateIso: String, count: Int, note: String) {
        viewModelScope.launch {
            val mk = dateIso.take(7)
            repo.addCancelledTiffinDateLog(
                CancelledTiffinLogEntity(
                    sourceId = sourceId,
                    monthKey = mk,
                    dateIso = dateIso,
                    cancelledCount = count.coerceAtLeast(1),
                    note = note
                )
            )
            _statusMessage.value = "Logged cancelled tiffin on ${DateUtils.formatDisplay(dateIso)}"
        }
    }

    fun deleteCancelledTiffinLog(log: CancelledTiffinLogEntity) {
        viewModelScope.launch { repo.deleteCancelledTiffinDateLog(log) }
    }

    fun saveIncomeSource(source: IncomeSourceEntity) {
        viewModelScope.launch {
            repo.saveIncomeSource(source, _selectedMonthKey.value)
            _statusMessage.value = "Saved income source '${source.name}'"
        }
    }

    fun deleteIncomeSource(sourceId: Long) {
        viewModelScope.launch {
            repo.deleteIncomeSource(sourceId, _selectedMonthKey.value)
            _statusMessage.value = "Deleted income source"
        }
    }

    fun saveIncomeEntry(entry: IncomeEntryEntity) {
        viewModelScope.launch {
            repo.saveIncomeEntry(entry)
            _statusMessage.value = "Saved income entry"
        }
    }

    fun deleteIncomeEntry(entry: IncomeEntryEntity) {
        viewModelScope.launch {
            repo.deleteIncomeEntry(entry)
            _statusMessage.value = "Deleted income entry"
        }
    }

    // ---- Expenses ----
    fun saveExpenseDefinition(def: ExpenseDefinitionEntity) {
        viewModelScope.launch {
            repo.saveExpenseDefinition(def, _selectedMonthKey.value)
            _statusMessage.value = "Saved expense '${def.name}'"
        }
    }

    fun togglePauseExpense(def: ExpenseDefinitionEntity) {
        viewModelScope.launch {
            repo.togglePauseExpenseDefinition(def, _selectedMonthKey.value)
        }
    }

    fun deleteExpenseDefinition(defId: Long) {
        viewModelScope.launch {
            repo.deleteExpenseDefinition(defId, _selectedMonthKey.value)
            _statusMessage.value = "Deleted expense rule"
        }
    }

    fun updateExpenseOccurrence(occ: ExpenseOccurrenceEntity) {
        viewModelScope.launch {
            repo.updateExpenseOccurrence(occ)
        }
    }

    fun markExpensePaid(occ: ExpenseOccurrenceEntity, amountPaid: Double, status: ExpenseStatus, note: String) {
        viewModelScope.launch {
            repo.updateExpenseOccurrence(
                occ.copy(
                    amountPaid = amountPaid.coerceIn(0.0, occ.amountDue),
                    status = status.name,
                    paidDateIso = if (status == ExpenseStatus.PAID || status == ExpenseStatus.PARTIAL) DateUtils.toIso(LocalDate.now()) else null,
                    notes = note
                )
            )
        }
    }

    fun deleteExpenseOccurrence(occ: ExpenseOccurrenceEntity) {
        viewModelScope.launch {
            repo.deleteExpenseOccurrence(occ)
            _statusMessage.value = "Deleted expense transaction"
        }
    }

    fun carryForwardUnpaidToNextMonth() {
        viewModelScope.launch {
            val current = _selectedMonthKey.value
            val next = DateUtils.monthKey(DateUtils.parseMonthKey(current).plusMonths(1))
            repo.ensureAndRecalculateMonth(next)
            repo.carryForwardUnpaidExpenses(current, next)
            _statusMessage.value = "Unpaid expenses carried forward to $next without double counting"
        }
    }

    // ---- Savings & Extra Expenses ----
    fun toggleMonthLock(monthKey: String) {
        viewModelScope.launch { repo.toggleLockMonth(monthKey) }
    }

    fun addExtraExpense(title: String, amount: Double, dateIso: String, category: String, notes: String) {
        viewModelScope.launch {
            val mk = _selectedMonthKey.value
            repo.addExtraExpense(
                ExtraExpenseEntity(
                    monthKey = mk,
                    title = title,
                    amount = amount,
                    dateIso = dateIso,
                    category = category,
                    notes = notes
                )
            )
            _statusMessage.value = "Recorded extra expense '$title'"
        }
    }

    fun deleteExtraExpense(item: ExtraExpenseEntity) {
        viewModelScope.launch { repo.deleteExtraExpense(item) }
    }

    fun transferUnusedExtraToSavings(amount: Double) {
        viewModelScope.launch {
            repo.recordExtraBudgetAction(
                ExtraBudgetActionEntity(
                    monthKey = _selectedMonthKey.value,
                    actionType = "TRANSFER_TO_SAVINGS",
                    amount = amount,
                    dateIso = DateUtils.toIso(LocalDate.now()),
                    note = "Manual transfer from unused extra budget"
                )
            )
            _statusMessage.value = "Transferred ₹${amount.toInt()} into Savings"
        }
    }

    fun carryForwardUnusedExtra(amount: Double) {
        viewModelScope.launch {
            val mk = _selectedMonthKey.value
            repo.recordExtraBudgetAction(
                ExtraBudgetActionEntity(
                    monthKey = mk,
                    actionType = "CARRY_FORWARD_NEXT_MONTH",
                    amount = amount,
                    dateIso = DateUtils.toIso(LocalDate.now()),
                    note = "Carried forward unused extra budget"
                )
            )
            val next = DateUtils.monthKey(DateUtils.parseMonthKey(mk).plusMonths(1))
            repo.ensureAndRecalculateMonth(next)
            _statusMessage.value = "Carried forward ₹${amount.toInt()} to $next"
        }
    }

    // ---- Rules & Custom Rules ----
    fun saveNewRuleSetVersion(
        newRuleSet: FinancialRuleSetEntity,
        recalculateHistorical: Boolean,
        onResult: (RuleValidationResult) -> Unit
    ) {
        viewModelScope.launch {
            val res = repo.saveNewRuleSetVersion(newRuleSet, recalculateHistorical)
            if (res.isValid) {
                _statusMessage.value = "Saved new rule version"
            }
            onResult(res)
        }
    }

    fun activateRuleSetVersion(ruleSet: FinancialRuleSetEntity) {
        viewModelScope.launch {
            repo.activateRuleSetVersion(ruleSet, _selectedMonthKey.value)
            _statusMessage.value = "Activated Rule Version v${ruleSet.versionNumber}"
        }
    }

    fun saveCustomRule(rule: CustomRuleEntity, onResult: (RuleValidationResult) -> Unit) {
        viewModelScope.launch {
            val existing = uiState.value.customRules
            val res = repo.saveCustomRule(rule, existing, _selectedMonthKey.value)
            if (res.isValid) {
                _statusMessage.value = "Saved custom rule '${rule.name}'"
            }
            onResult(res)
        }
    }

    fun deleteCustomRule(ruleId: Long) {
        viewModelScope.launch {
            repo.deleteCustomRule(ruleId, _selectedMonthKey.value)
            _statusMessage.value = "Deleted custom rule"
        }
    }

    // ---- PDF Reports ----
    fun generatePdfReport(
        mode: String, // MONTH, ANNUAL, RANGE
        startMonthKey: String,
        endMonthKey: String,
        sections: PdfReportSections
    ) {
        viewModelScope.launch {
            _pdfState.value = _pdfState.value.copy(isGenerating = true, statusMessage = null)
            val result = withContext(Dispatchers.IO) {
                val allSnaps = db.snapshotDao().getAllSnapshots().filter {
                    it.monthKey >= startMonthKey && it.monthKey <= endMonthKey
                }
                val allInc = db.incomeDao().getAllEntries().filter {
                    it.monthKey >= startMonthKey && it.monthKey <= endMonthKey
                }
                val allExp = db.expenseDao().getAllOccurrences().filter {
                    it.monthKey >= startMonthKey && it.monthKey <= endMonthKey
                }
                val allExtra = db.extraExpenseDao().getAllExtraExpenses().filter {
                    it.monthKey >= startMonthKey && it.monthKey <= endMonthKey
                }
                val activeRule = db.ruleSetDao().getActiveRuleSet()
                val cumulative = db.snapshotDao().getAllSnapshots().sumOf { it.finalSavings }
                val wallet = db.notificationAndWalletDao().getWalletBalance()?.let {
                    it.openingCashBalance + it.currentCashAdjustment
                } ?: 400.0

                val label = if (startMonthKey == endMonthKey) {
                    DateUtils.formatMonthTitle(startMonthKey, uiState.value.preferences.language)
                } else {
                    "$startMonthKey to $endMonthKey"
                }
                val outFile = File(File(app.cacheDir, "reports"), "DhamuBudget_${mode}_${startMonthKey}.pdf")
                val input = PdfReportInput(
                    title = when (mode) {
                        "ANNUAL" -> "Annual Financial Report"
                        "RANGE" -> "Custom Range Report"
                        else -> "Monthly Financial Report"
                    },
                    periodLabel = label,
                    language = uiState.value.preferences.language,
                    snapshots = allSnaps,
                    incomeEntries = allInc,
                    expenseOccurrences = allExp,
                    extraExpenses = allExtra,
                    ruleSet = activeRule,
                    cumulativeSavingsTotal = cumulative,
                    walletCashBalance = wallet,
                    sections = sections
                )
                PdfReportGenerator.generatePdfFile(app, input, outFile)
                val bitmaps = PdfReportGenerator.renderPdfPagesToBitmaps(outFile)
                outFile to bitmaps
            }
            _pdfState.value = PdfPreviewState(
                isGenerating = false,
                generatedFile = result.first,
                previewPages = result.second,
                statusMessage = "PDF generated (${result.second.size} page(s))"
            )
        }
    }

    fun downloadGeneratedPdfToDownloads() {
        val file = _pdfState.value.generatedFile ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val uri = PdfReportGenerator.savePdfToDownloads(app, file, file.name)
            _statusMessage.value = if (uri != null) "Saved PDF to Downloads/DhamuBudget/${file.name}" else "Failed to save PDF"
        }
    }

    // ---- Backup & Restore ----
    fun exportBackupJsonToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val json = BackupManager.exportJsonString(db)
            app.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            }
            _statusMessage.value = "JSON backup saved successfully"
        }
    }

    fun shareBackupJson() {
        viewModelScope.launch(Dispatchers.IO) {
            val json = BackupManager.exportJsonString(db)
            withContext(Dispatchers.Main) {
                BackupManager.writeAndShareFile(
                    app,
                    "DhamuBudget_Backup_${DateUtils.toIso(LocalDate.now())}.json",
                    json,
                    "application/json"
                )
            }
        }
    }

    fun restoreBackupJsonFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val raw = app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.readText()
            if (raw.isNullOrBlank()) {
                _statusMessage.value = "Selected backup file is empty"
                return@launch
            }
            val result = BackupManager.restoreFromJsonString(db, raw)
            _statusMessage.value = result.fold(
                onSuccess = { count -> "Restored backup successfully ($count records)" },
                onFailure = { err -> "Restore failed: ${err.message}" }
            )
        }
    }

    fun exportCsvToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val csv = BackupManager.exportExcelCompatibleCsv(db)
            app.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(csv.toByteArray(Charsets.UTF_8))
            }
            _statusMessage.value = "Excel-compatible CSV exported"
        }
    }

    fun shareCsv() {
        viewModelScope.launch(Dispatchers.IO) {
            val csv = BackupManager.exportExcelCompatibleCsv(db)
            withContext(Dispatchers.Main) {
                BackupManager.writeAndShareFile(
                    app,
                    "DhamuBudget_Export_${DateUtils.toIso(LocalDate.now())}.csv",
                    csv,
                    "text/csv"
                )
            }
        }
    }

    // ---- Settings, Wallet, Notifications, Security ----
    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch { prefsStore.setLanguage(lang) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsStore.setThemeMode(mode) }
    }

    fun setDefaultStartMonth(monthKey: String) {
        viewModelScope.launch {
            prefsStore.setDefaultStartMonth(monthKey)
            selectMonth(monthKey)
        }
    }

    fun updateWalletBalance(opening: Double, adjustment: Double, note: String) {
        viewModelScope.launch {
            repo.updateWalletBalance(opening, adjustment, note)
            _statusMessage.value = "Cash in hand balance updated"
        }
    }

    fun updateNotificationConfig(config: NotificationConfigEntity) {
        viewModelScope.launch { repo.updateNotificationConfig(config) }
    }

    fun setMasterNotifications(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setNotificationsMasterEnabled(enabled)
            ReminderNotifier.schedulePeriodicReminders(app, enabled)
        }
    }

    fun triggerNotificationCheckNow() {
        ReminderNotifier.triggerImmediateCheck(app)
        _statusMessage.value = "Running offline notification check"
    }

    fun setPin(pin: String) {
        viewModelScope.launch {
            prefsStore.setPin(pin)
            _statusMessage.value = "PIN lock enabled"
        }
    }

    fun disablePin() {
        viewModelScope.launch {
            prefsStore.disablePin()
            _isUnlocked.value = true
            _statusMessage.value = "PIN lock disabled"
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setBiometricEnabled(enabled) }
    }

    fun verifyPinAndUnlock(rawPin: String): Boolean {
        val ok = prefsStore.verifyPin(rawPin, uiState.value.preferences.pinHash)
        if (ok) _isUnlocked.value = true
        return ok
    }

    fun unlockWithBiometric() {
        _isUnlocked.value = true
    }

    fun resetAllDataToDefaults() {
        viewModelScope.launch(Dispatchers.IO) {
            db.clearAllTables()
            DatabaseSeeder.seedInitialDataIfEmpty(db, prefsStore)
            _selectedMonthKey.value = "2026-12"
            repo.ensureAndRecalculateMonth("2026-12")
            repo.ensureAndRecalculateMonth("2027-01")
            _statusMessage.value = "All data reset to default December 2026 & January 2027 records"
        }
    }
}

package com.example

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DatabaseSeeder
import com.example.data.local.DhamuDatabase
import com.example.data.local.ExpectedPaymentEntity
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.FinancialRuleEngine
import com.example.domain.model.AppLanguage
import com.example.domain.model.DueDateTracker
import com.example.domain.model.DueDateUrgency
import com.example.domain.model.ExpectedPaymentFrequency
import com.example.domain.model.ExpectedPaymentStatus
import com.example.domain.model.ExpectedPaymentType
import com.example.domain.model.IstClockUtils
import com.example.service.CrashLogger
import com.example.service.ReminderNotifier
import com.example.ui.viewmodel.DhamuViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ExpectedPaymentsAndDbRobolectricTest {

    @get:Rule
    val timeout: Timeout = Timeout(60, TimeUnit.SECONDS)

    @Test
    fun concurrent_seeding_is_atomic_and_prevents_duplicates_on_api29() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val executor = Executors.newFixedThreadPool(4)
        val db = Room.inMemoryDatabaseBuilder(context, DhamuDatabase::class.java)
            .setQueryExecutor(executor)
            .setTransactionExecutor(executor)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking(Dispatchers.IO) {
                withTimeout(30_000L) {
                    val repo = FinanceRepository(db)
                    val jobs = (1..10).map {
                        async(Dispatchers.IO) {
                            DatabaseSeeder.seedInitialDataIfEmpty(db)
                            repo.ensureAndRecalculateMonth("2026-12")
                            repo.ensureAndRecalculateMonth("2027-01")
                        }
                    }
                    jobs.awaitAll()

                    assertEquals(1, db.ruleSetDao().getAllRuleSets().size)
                    assertEquals(1, db.incomeDao().getSources().size)
                    assertEquals(4, db.incomeDao().getAllEntries().size)
                    assertEquals(7, db.expenseDao().getDefinitions().size)

                    val decSnap = db.snapshotDao().getSnapshot("2026-12")!!
                    val janSnap = db.snapshotDao().getSnapshot("2027-01")!!
                    assertEquals(4850.0, decSnap.expectedIncome, 0.01)
                    assertEquals(3625.0, decSnap.totalExpenses, 0.01)
                    assertEquals(600.0, decSnap.finalSavings, 0.01)
                    assertEquals(625.0, decSnap.allocatedExtraBudget, 0.01)

                    assertEquals(4775.0, janSnap.expectedIncome, 0.01)
                    assertEquals(1795.0, janSnap.totalExpenses, 0.01)
                    assertEquals(1980.0, janSnap.finalSavings, 0.01)
                    assertEquals(1000.0, janSnap.allocatedExtraBudget, 0.01)
                }
            }
        } finally {
            db.close()
            executor.shutdownNow()
        }
    }

    @Test
    fun notification_uses_monochrome_vector_icon_not_adaptive_launcher_on_api29() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(Build.VERSION_CODES.Q, Build.VERSION.SDK_INT)

        ReminderNotifier.showNotification(
            context = context,
            id = 9001,
            title = "API 29 Stability Check",
            message = "Notification small icon validation"
        )

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(nm)
        val posted = shadowNm.getNotification(9001)
        assertNotNull("Expected notification to be posted safely on API 29", posted)
        assertEquals(R.drawable.ic_stat_dhamu, posted!!.smallIcon.resId)
        assertNotEquals(R.mipmap.ic_launcher, posted.smallIcon.resId)
    }

    @Test
    fun crash_logger_records_and_clears_errors_cleanly() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        CrashLogger.clearLogs(context)
        CrashLogger.recordError(
            context = context,
            tag = "StabilityAudit",
            message = "Test non-fatal audit entry",
            throwable = IllegalStateException("Synthetic check")
        )
        val logs = CrashLogger.readLogs(context)
        assertTrue(logs.contains("StabilityAudit"))
        assertTrue(logs.contains("Synthetic check"))

        CrashLogger.clearLogs(context)
        assertFalse(CrashLogger.readLogs(context).contains("StabilityAudit"))
    }

    @Test
    fun ist_clock_midnight_rollover_and_due_date_tracking_work_across_languages() {
        val beforeMidnight = ZonedDateTime.of(2026, 12, 17, 23, 59, 59, 0, IstClockUtils.IST_ZONE)
        val afterMidnight = beforeMidnight.plusSeconds(2)

        assertEquals(LocalDate.of(2026, 12, 17), beforeMidnight.toLocalDate())
        assertEquals(LocalDate.of(2026, 12, 18), afterMidnight.toLocalDate())
        assertTrue(IstClockUtils.formatLiveTime(afterMidnight).endsWith("IST"))
        assertEquals("શુક્રવાર", IstClockUtils.formatWeekday(afterMidnight.dayOfWeek, AppLanguage.GUJARATI))
        assertEquals("शुक्रवार", IstClockUtils.formatWeekday(afterMidnight.dayOfWeek, AppLanguage.HINDI))
        assertEquals("Friday", IstClockUtils.formatWeekday(afterMidnight.dayOfWeek, AppLanguage.ENGLISH))

        val app = ApplicationProvider.getApplicationContext<DhamuBudgetApp>()
        assertTrue(app.isRobolectricRuntime)
        val vm = DhamuViewModel(app)
        vm.refreshIstNow(afterMidnight)
        assertEquals(LocalDate.of(2026, 12, 18), vm.istNow.value.toLocalDate())

        val paid = DueDateTracker.evaluate("2026-12-18", isPaidOrReceived = true, todayIst = LocalDate.of(2026, 12, 18))
        assertEquals(DueDateUrgency.PAID, paid.urgency)

        val upcoming = DueDateTracker.evaluate("2026-12-25", isPaidOrReceived = false, todayIst = LocalDate.of(2026, 12, 17))
        assertEquals(DueDateUrgency.UPCOMING, upcoming.urgency)
        assertEquals(8L, upcoming.remainingDays)

        val dueSoon = DueDateTracker.evaluate("2026-12-18", isPaidOrReceived = false, todayIst = LocalDate.of(2026, 12, 16))
        assertEquals(DueDateUrgency.DUE_SOON, dueSoon.urgency)
        assertEquals(2L, dueSoon.remainingDays)

        val dueToday = DueDateTracker.evaluate("2026-12-18", isPaidOrReceived = false, todayIst = afterMidnight.toLocalDate())
        assertEquals(DueDateUrgency.DUE_TODAY, dueToday.urgency)
        assertEquals(0L, dueToday.remainingDays)

        val overdue = DueDateTracker.evaluate("2026-12-18", isPaidOrReceived = false, todayIst = LocalDate.of(2026, 12, 19))
        assertEquals(DueDateUrgency.OVERDUE, overdue.urgency)
        assertEquals(-1L, overdue.remainingDays)
    }

    @Test
    fun expected_payments_never_count_pending_as_actual_and_prevent_duplicate_settlements() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val executor = Executors.newFixedThreadPool(4)
        val db = Room.inMemoryDatabaseBuilder(context, DhamuDatabase::class.java)
            .setQueryExecutor(executor)
            .setTransactionExecutor(executor)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking(Dispatchers.IO) {
                withTimeout(30_000L) {
                    val repo = FinanceRepository(db)
                    DatabaseSeeder.seedInitialDataIfEmpty(db)
                    repo.ensureAndRecalculateMonth("2026-12")

                    val incId = repo.saveExpectedPayment(
                        ExpectedPaymentEntity(
                            paymentType = ExpectedPaymentType.EXPECTED_INCOME.name,
                            personOrName = "Freelance Client",
                            amount = 5000.0,
                            expectedDateIso = "2026-12-20",
                            frequency = ExpectedPaymentFrequency.MONTHLY.name,
                            notes = "Monthly retainer",
                            monthKey = "2026-12",
                            createdAtIso = "2026-12-02"
                        )
                    )
                    val expId = repo.saveExpectedPayment(
                        ExpectedPaymentEntity(
                            paymentType = ExpectedPaymentType.EXPECTED_EXPENSE.name,
                            personOrName = "Internet Recharge",
                            amount = 1200.0,
                            expectedDateIso = "2026-12-15",
                            frequency = ExpectedPaymentFrequency.CUSTOM.name,
                            customIntervalDays = 10,
                            notes = "Every 10 days",
                            monthKey = "2026-12",
                            createdAtIso = "2026-12-02"
                        )
                    )
                    // Duplicate expected payment on same type, name (case-insensitive) and date is blocked
                    val dupSaveId = repo.saveExpectedPayment(
                        ExpectedPaymentEntity(
                            paymentType = ExpectedPaymentType.EXPECTED_INCOME.name,
                            personOrName = " freelance client ",
                            amount = 5000.0,
                            expectedDateIso = "2026-12-20",
                            frequency = ExpectedPaymentFrequency.MONTHLY.name,
                            monthKey = "2026-12",
                            createdAtIso = "2026-12-02"
                        )
                    )
                    assertEquals(-1L, dupSaveId)
                    assertEquals(2, db.expectedPaymentDao().getAll().size)

                    val ruleSet = db.ruleSetDao().getActiveRuleSet()!!
                    var summary = FinancialRuleEngine.calculateExpectedPaymentsSummary(
                        expectedPayments = db.expectedPaymentDao().getAll(),
                        allIncomeEntries = db.incomeDao().getAllEntries(),
                        allExpenseOccurrences = db.expenseDao().getAllOccurrences(),
                        allExtraExpenses = db.extraExpenseDao().getAllExtraExpenses(),
                        activeRuleSet = ruleSet
                    )
                    assertEquals(5000.0, summary.totalExpectedIncome, 0.01)
                    assertEquals(1200.0, summary.totalExpectedExpenses, 0.01)
                    assertEquals(0.0, summary.currentActualBalance, 0.01)
                    assertEquals(3800.0, summary.projectedFutureBalance, 0.01)
                    assertTrue(summary.expectedSavings > 0.0)

                    assertTrue(repo.settleExpectedPayment(incId, paymentDelta = 2000.0, settlementDateIso = "2026-12-10"))
                    val partialInc = db.expectedPaymentDao().getById(incId)!!
                    assertEquals(ExpectedPaymentStatus.PARTIAL.name, partialInc.status)
                    assertEquals(2000.0, partialInc.paidAmount, 0.01)
                    assertEquals(3000.0, (partialInc.amount - partialInc.paidAmount), 0.01)
                    val partialBadge = DueDateTracker.evaluate(
                        targetDateIso = partialInc.expectedDateIso,
                        isPaidOrReceived = false,
                        isPartial = true,
                        todayIst = LocalDate.of(2026, 12, 10)
                    )
                    assertEquals(DueDateUrgency.PARTIAL, partialBadge.urgency)

                    summary = FinancialRuleEngine.calculateExpectedPaymentsSummary(
                        expectedPayments = db.expectedPaymentDao().getAll(),
                        allIncomeEntries = db.incomeDao().getAllEntries(),
                        allExpenseOccurrences = db.expenseDao().getAllOccurrences(),
                        allExtraExpenses = db.extraExpenseDao().getAllExtraExpenses(),
                        activeRuleSet = ruleSet
                    )
                    assertEquals(2000.0, summary.currentActualBalance, 0.01)
                    assertEquals(3000.0, summary.totalExpectedIncome, 0.01)
                    assertEquals(3800.0, summary.projectedFutureBalance, 0.01)

                    val settleCalls = (1..3).map {
                        async(Dispatchers.IO) {
                            repo.settleExpectedPayment(incId, paymentDelta = null, settlementDateIso = "2026-12-20")
                        }
                    }.awaitAll()
                    assertEquals(1, settleCalls.count { it })
                    val completedInc = db.expectedPaymentDao().getById(incId)!!
                    assertEquals(ExpectedPaymentStatus.COMPLETED.name, completedInc.status)
                    assertEquals(5000.0, db.incomeDao().getAllEntries().sumOf { it.actualReceivedAmount ?: 0.0 }, 0.01)

                    val nextMonthly = db.expectedPaymentDao().getAll().firstOrNull {
                        it.personOrName == "Freelance Client" && it.expectedDateIso == "2027-01-20"
                    }
                    assertNotNull(nextMonthly)
                    assertEquals(ExpectedPaymentStatus.PENDING.name, nextMonthly!!.status)

                    assertTrue(repo.settleExpectedPayment(expId, paymentDelta = null, settlementDateIso = "2026-12-15"))
                    assertFalse(repo.settleExpectedPayment(expId, paymentDelta = null, settlementDateIso = "2026-12-15"))
                    assertEquals(1200.0, db.expenseDao().getAllOccurrences().sumOf { it.amountPaid }, 0.01)
                    val nextCustom = db.expectedPaymentDao().getAll().firstOrNull {
                        it.personOrName == "Internet Recharge" && it.expectedDateIso == "2026-12-25"
                    }
                    assertNotNull(nextCustom)

                    repo.rescheduleExpectedPayment(nextCustom!!.id, "2026-12-28")
                    assertEquals("2026-12-28", db.expectedPaymentDao().getById(nextCustom.id)!!.expectedDateIso)
                    repo.deleteExpectedPayment(nextCustom.id)
                    assertEquals(null, db.expectedPaymentDao().getById(nextCustom.id))
                }
            }
        } finally {
            db.close()
            executor.shutdownNow()
        }
    }

    @Test
    fun room_migration_1_to_2_preserves_existing_user_data_without_deletion() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v1_v2_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `rule_sets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `versionNumber` INTEGER NOT NULL, `effectiveFromMonth` TEXT NOT NULL, `applyScope` TEXT NOT NULL, `createdAtIso` TEXT NOT NULL, `note` TEXT NOT NULL, `tiffinPrice` REAL NOT NULL, `tiffinsPerDay` INTEGER NOT NULL, `maxPayableDaysPerPayment` INTEGER NOT NULL, `additionalIncomePerPayment` REAL NOT NULL, `paymentDay1` INTEGER NOT NULL, `paymentDay2` INTEGER NOT NULL, `defaultMonthlyCancelledTiffins` INTEGER NOT NULL, `savingsPercentage` REAL NOT NULL, `minBasicSavings` REAL NOT NULL, `maxBasicSavings` REAL NOT NULL, `savingsRoundingMultiple` REAL NOT NULL, `savingsTargetMultiple` REAL NOT NULL, `maxAdjustmentTransfer` REAL NOT NULL, `protectedReserve` REAL NOT NULL, `maxExtraExpenseBudget` REAL NOT NULL, `enableBasicSavingsRule` INTEGER NOT NULL, `enableSavingsLimitsRule` INTEGER NOT NULL, `enableTargetAdjustmentRule` INTEGER NOT NULL, `enableExtraOverflowRule` INTEGER NOT NULL, `enableCustomRules` INTEGER NOT NULL, `executionOrderCsv` TEXT NOT NULL, `isActive` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `custom_rules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `priorityOrder` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `effectiveFromMonth` TEXT NOT NULL, `applyScope` TEXT NOT NULL, `cond1LeftMetric` TEXT NOT NULL, `cond1Operator` TEXT NOT NULL, `cond1RightValue` REAL NOT NULL, `logicalOp` TEXT NOT NULL, `cond2LeftMetric` TEXT NOT NULL, `cond2Operator` TEXT NOT NULL, `cond2RightValue` REAL NOT NULL, `targetField` TEXT NOT NULL, `actionOp` TEXT NOT NULL, `actionValue` REAL NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `income_sources` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `frequency` TEXT NOT NULL, `isTiffinBased` INTEGER NOT NULL, `fixedAmount` REAL NOT NULL, `tiffinsPerDay` INTEGER NOT NULL, `pricePerTiffin` REAL NOT NULL, `maxPayableDaysPerPayment` INTEGER NOT NULL, `additionalFixedIncomePerPayment` REAL NOT NULL, `paymentDay1` INTEGER NOT NULL, `paymentDay2` INTEGER NOT NULL, `intervalDays` INTEGER NOT NULL, `startDateIso` TEXT NOT NULL, `endDateIso` TEXT, `isActive` INTEGER NOT NULL, `notes` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `income_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceId` INTEGER NOT NULL, `sourceName` TEXT NOT NULL, `monthKey` TEXT NOT NULL, `expectedDateIso` TEXT NOT NULL, `receivedDateIso` TEXT, `payableTiffins` INTEGER NOT NULL, `cancelledTiffins` INTEGER NOT NULL, `tiffinPrice` REAL NOT NULL, `additionalIncome` REAL NOT NULL, `expectedAmount` REAL NOT NULL, `actualReceivedAmount` REAL, `isOverride` INTEGER NOT NULL, `status` TEXT NOT NULL, `notes` TEXT NOT NULL, `dedupKey` TEXT NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_income_entries_dedupKey` ON `income_entries` (`dedupKey`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `cancelled_tiffin_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceId` INTEGER NOT NULL, `monthKey` TEXT NOT NULL, `dateIso` TEXT NOT NULL, `cancelledCount` INTEGER NOT NULL, `note` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `expense_definitions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `amount` REAL NOT NULL, `category` TEXT NOT NULL, `expenseType` TEXT NOT NULL, `frequency` TEXT NOT NULL, `intervalDays` INTEGER NOT NULL, `dayOfMonth` INTEGER NOT NULL, `startDateIso` TEXT NOT NULL, `endDateIso` TEXT, `isPaused` INTEGER NOT NULL, `notes` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `expense_occurrences` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `definitionId` INTEGER NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `expenseType` TEXT NOT NULL, `monthKey` TEXT NOT NULL, `originalMonthKey` TEXT NOT NULL, `dueDateIso` TEXT NOT NULL, `amountDue` REAL NOT NULL, `amountPaid` REAL NOT NULL, `status` TEXT NOT NULL, `isCarriedForward` INTEGER NOT NULL, `paidDateIso` TEXT, `notes` TEXT NOT NULL, `dedupKey` TEXT NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_expense_occurrences_dedupKey` ON `expense_occurrences` (`dedupKey`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `extra_expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `monthKey` TEXT NOT NULL, `title` TEXT NOT NULL, `amount` REAL NOT NULL, `dateIso` TEXT NOT NULL, `category` TEXT NOT NULL, `notes` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `extra_budget_actions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `monthKey` TEXT NOT NULL, `actionType` TEXT NOT NULL, `amount` REAL NOT NULL, `dateIso` TEXT NOT NULL, `note` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `monthly_snapshots` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `monthKey` TEXT NOT NULL, `periodStartIso` TEXT NOT NULL, `periodEndIso` TEXT NOT NULL, `expectedIncome` REAL NOT NULL, `actualReceivedIncome` REAL NOT NULL, `totalExpenses` REAL NOT NULL, `paidExpenses` REAL NOT NULL, `pendingExpenses` REAL NOT NULL, `cancelledTiffins` INTEGER NOT NULL, `remainingBalance` REAL NOT NULL, `deficitAmount` REAL NOT NULL, `basicSavings` REAL NOT NULL, `adjustmentTransferToSavings` REAL NOT NULL, `overflowTransferToSavings` REAL NOT NULL, `manualTransferToSavings` REAL NOT NULL, `finalSavings` REAL NOT NULL, `allocatedExtraBudget` REAL NOT NULL, `actualExtraSpending` REAL NOT NULL, `protectedReserve` REAL NOT NULL, `freelySpendableBudget` REAL NOT NULL, `carriedForwardExtraIn` REAL NOT NULL, `carriedForwardExtraOut` REAL NOT NULL, `appliedRuleVersion` INTEGER NOT NULL, `isLocked` INTEGER NOT NULL, `updatedAtIso` TEXT NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_monthly_snapshots_monthKey` ON `monthly_snapshots` (`monthKey`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `notification_configs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `typeId` TEXT NOT NULL, `title` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `hour` INTEGER NOT NULL, `minute` INTEGER NOT NULL, `daysBefore` INTEGER NOT NULL, `customNote` TEXT NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_notification_configs_typeId` ON `notification_configs` (`typeId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `wallet_balances` (`id` INTEGER NOT NULL, `openingCashBalance` REAL NOT NULL, `currentCashAdjustment` REAL NOT NULL, `note` TEXT NOT NULL, `updatedAtIso` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("INSERT INTO `wallet_balances` VALUES (1, 400.0, 250.0, 'Preserved user cash', '2026-12-02')")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val executor = Executors.newSingleThreadExecutor()
        val migratedDb = Room.databaseBuilder(context, DhamuDatabase::class.java, dbName)
            .setQueryExecutor(executor)
            .setTransactionExecutor(executor)
            .addMigrations(DhamuDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking(Dispatchers.IO) {
                withTimeout(30_000L) {
                    val wallet = migratedDb.notificationAndWalletDao().getWalletBalance()
                    assertNotNull(wallet)
                    assertEquals(400.0, wallet!!.openingCashBalance, 0.01)
                    assertEquals(250.0, wallet.currentCashAdjustment, 0.01)

                    migratedDb.expectedPaymentDao().insertOrReplace(
                        ExpectedPaymentEntity(
                            paymentType = ExpectedPaymentType.EXPECTED_INCOME.name,
                            personOrName = "Migrated User Test",
                            amount = 999.0,
                            expectedDateIso = "2026-12-22",
                            monthKey = "2026-12",
                            createdAtIso = "2026-12-02"
                        )
                    )
                    assertEquals(1, migratedDb.expectedPaymentDao().getAll().size)
                }
            }
        } finally {
            migratedDb.close()
            executor.shutdownNow()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun room_migration_2_to_3_updates_papa_dates_removes_future_canteen_preserves_history_and_dedups() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v2_v3_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `rule_sets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `versionNumber` INTEGER NOT NULL, `effectiveFromMonth` TEXT NOT NULL, `applyScope` TEXT NOT NULL, `createdAtIso` TEXT NOT NULL, `note` TEXT NOT NULL, `tiffinPrice` REAL NOT NULL, `tiffinsPerDay` INTEGER NOT NULL, `maxPayableDaysPerPayment` INTEGER NOT NULL, `additionalIncomePerPayment` REAL NOT NULL, `paymentDay1` INTEGER NOT NULL, `paymentDay2` INTEGER NOT NULL, `defaultMonthlyCancelledTiffins` INTEGER NOT NULL, `savingsPercentage` REAL NOT NULL, `minBasicSavings` REAL NOT NULL, `maxBasicSavings` REAL NOT NULL, `savingsRoundingMultiple` REAL NOT NULL, `savingsTargetMultiple` REAL NOT NULL, `maxAdjustmentTransfer` REAL NOT NULL, `protectedReserve` REAL NOT NULL, `maxExtraExpenseBudget` REAL NOT NULL, `enableBasicSavingsRule` INTEGER NOT NULL, `enableSavingsLimitsRule` INTEGER NOT NULL, `enableTargetAdjustmentRule` INTEGER NOT NULL, `enableExtraOverflowRule` INTEGER NOT NULL, `enableCustomRules` INTEGER NOT NULL, `executionOrderCsv` TEXT NOT NULL, `isActive` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `custom_rules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `priorityOrder` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `effectiveFromMonth` TEXT NOT NULL, `applyScope` TEXT NOT NULL, `cond1LeftMetric` TEXT NOT NULL, `cond1Operator` TEXT NOT NULL, `cond1RightValue` REAL NOT NULL, `logicalOp` TEXT NOT NULL, `cond2LeftMetric` TEXT NOT NULL, `cond2Operator` TEXT NOT NULL, `cond2RightValue` REAL NOT NULL, `targetField` TEXT NOT NULL, `actionOp` TEXT NOT NULL, `actionValue` REAL NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `income_sources` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `frequency` TEXT NOT NULL, `isTiffinBased` INTEGER NOT NULL, `fixedAmount` REAL NOT NULL, `tiffinsPerDay` INTEGER NOT NULL, `pricePerTiffin` REAL NOT NULL, `maxPayableDaysPerPayment` INTEGER NOT NULL, `additionalFixedIncomePerPayment` REAL NOT NULL, `paymentDay1` INTEGER NOT NULL, `paymentDay2` INTEGER NOT NULL, `intervalDays` INTEGER NOT NULL, `startDateIso` TEXT NOT NULL, `endDateIso` TEXT, `isActive` INTEGER NOT NULL, `notes` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `income_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceId` INTEGER NOT NULL, `sourceName` TEXT NOT NULL, `monthKey` TEXT NOT NULL, `expectedDateIso` TEXT NOT NULL, `receivedDateIso` TEXT, `payableTiffins` INTEGER NOT NULL, `cancelledTiffins` INTEGER NOT NULL, `tiffinPrice` REAL NOT NULL, `additionalIncome` REAL NOT NULL, `expectedAmount` REAL NOT NULL, `actualReceivedAmount` REAL, `isOverride` INTEGER NOT NULL, `status` TEXT NOT NULL, `notes` TEXT NOT NULL, `dedupKey` TEXT NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_income_entries_dedupKey` ON `income_entries` (`dedupKey`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `cancelled_tiffin_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceId` INTEGER NOT NULL, `monthKey` TEXT NOT NULL, `dateIso` TEXT NOT NULL, `cancelledCount` INTEGER NOT NULL, `note` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `expense_definitions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `amount` REAL NOT NULL, `category` TEXT NOT NULL, `expenseType` TEXT NOT NULL, `frequency` TEXT NOT NULL, `intervalDays` INTEGER NOT NULL, `dayOfMonth` INTEGER NOT NULL, `startDateIso` TEXT NOT NULL, `endDateIso` TEXT, `isPaused` INTEGER NOT NULL, `notes` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `expense_occurrences` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `definitionId` INTEGER NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `expenseType` TEXT NOT NULL, `monthKey` TEXT NOT NULL, `originalMonthKey` TEXT NOT NULL, `dueDateIso` TEXT NOT NULL, `amountDue` REAL NOT NULL, `amountPaid` REAL NOT NULL, `status` TEXT NOT NULL, `isCarriedForward` INTEGER NOT NULL, `paidDateIso` TEXT, `notes` TEXT NOT NULL, `dedupKey` TEXT NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_expense_occurrences_dedupKey` ON `expense_occurrences` (`dedupKey`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `extra_expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `monthKey` TEXT NOT NULL, `title` TEXT NOT NULL, `amount` REAL NOT NULL, `dateIso` TEXT NOT NULL, `category` TEXT NOT NULL, `notes` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `extra_budget_actions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `monthKey` TEXT NOT NULL, `actionType` TEXT NOT NULL, `amount` REAL NOT NULL, `dateIso` TEXT NOT NULL, `note` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `monthly_snapshots` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `monthKey` TEXT NOT NULL, `periodStartIso` TEXT NOT NULL, `periodEndIso` TEXT NOT NULL, `expectedIncome` REAL NOT NULL, `actualReceivedIncome` REAL NOT NULL, `totalExpenses` REAL NOT NULL, `paidExpenses` REAL NOT NULL, `pendingExpenses` REAL NOT NULL, `cancelledTiffins` INTEGER NOT NULL, `remainingBalance` REAL NOT NULL, `deficitAmount` REAL NOT NULL, `basicSavings` REAL NOT NULL, `adjustmentTransferToSavings` REAL NOT NULL, `overflowTransferToSavings` REAL NOT NULL, `manualTransferToSavings` REAL NOT NULL, `finalSavings` REAL NOT NULL, `allocatedExtraBudget` REAL NOT NULL, `actualExtraSpending` REAL NOT NULL, `protectedReserve` REAL NOT NULL, `freelySpendableBudget` REAL NOT NULL, `carriedForwardExtraIn` REAL NOT NULL, `carriedForwardExtraOut` REAL NOT NULL, `appliedRuleVersion` INTEGER NOT NULL, `isLocked` INTEGER NOT NULL, `updatedAtIso` TEXT NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_monthly_snapshots_monthKey` ON `monthly_snapshots` (`monthKey`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `notification_configs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `typeId` TEXT NOT NULL, `title` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `hour` INTEGER NOT NULL, `minute` INTEGER NOT NULL, `daysBefore` INTEGER NOT NULL, `customNote` TEXT NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_notification_configs_typeId` ON `notification_configs` (`typeId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `wallet_balances` (`id` INTEGER NOT NULL, `openingCashBalance` REAL NOT NULL, `currentCashAdjustment` REAL NOT NULL, `note` TEXT NOT NULL, `updatedAtIso` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `expected_payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `paymentType` TEXT NOT NULL, `personOrName` TEXT NOT NULL, `amount` REAL NOT NULL, `paidAmount` REAL NOT NULL, `expectedDateIso` TEXT NOT NULL, `frequency` TEXT NOT NULL, `customIntervalDays` INTEGER NOT NULL, `status` TEXT NOT NULL, `notes` TEXT NOT NULL, `completedAtIso` TEXT, `settlementCount` INTEGER NOT NULL, `monthKey` TEXT NOT NULL, `createdAtIso` TEXT NOT NULL)")

                        db.execSQL("INSERT INTO `rule_sets` VALUES (1, 1, '2026-12', 'ALL_MONTHS', '2026-12-02', 'Legacy v2', 75.0, 2, 15, 400.0, 7, 17, 7, 50.0, 100.0, 1000.0, 100.0, 500.0, 200.0, 150.0, 1000.0, 1, 1, 1, 1, 1, 'BASIC_SAVINGS,SAVINGS_LIMITS,TARGET_ADJUSTMENT,EXTRA_BUDGET_OVERFLOW,CUSTOM_RULES', 1)")
                        db.execSQL("INSERT INTO `income_sources` VALUES (1, 'Father', 'TIFFIN_CYCLE', 1, 0.0, 2, 75.0, 15, 400.0, 7, 17, 30, '2026-12-02', NULL, 1, '')")
                        db.execSQL("INSERT INTO `income_entries` VALUES (1, 1, 'Father (Payment 2)', '2026-12', '2027-01-07', NULL, 30, 4, 75.0, 400.0, 2350.0, NULL, 0, 'EXPECTED', 'Legacy', 'inc_1_2026-12_2')")
                        db.execSQL("INSERT INTO `income_entries` VALUES (2, 1, 'Father (Payment 2)', '2026-11', '2026-11-07', '2026-11-07', 30, 4, 75.0, 400.0, 2350.0, 2350.0, 0, 'RECEIVED', 'Historical', 'inc_1_2026-11_2')")
                        db.execSQL("INSERT INTO `expense_definitions` VALUES (1, 'Canteen', 20.0, 'Food', 'RECURRING', 'DAILY', 1, 1, '2026-12-02', NULL, 0, 'Every day')")
                        db.execSQL("INSERT INTO `expense_definitions` VALUES (2, 'Rasikbhai', 2300.0, 'Personal', 'ONE_TIME', 'ONCE', 1, 18, '2026-12-18', NULL, 0, '')")
                        db.execSQL("INSERT INTO `expense_occurrences` VALUES (1, 1, 'Canteen', 'Food', 'RECURRING', '2026-12', '2026-12', '2026-12-01', 20.0, 20.0, 'PAID', 0, '2026-12-01', 'Paid historical', 'exp_1_2026-12-01')")
                        db.execSQL("INSERT INTO `expense_occurrences` VALUES (2, 1, 'Canteen', 'Food', 'RECURRING', '2099-01', '2099-01', '2099-01-15', 20.0, 0.0, 'PENDING', 0, NULL, 'Future pending', 'exp_1_2099-01-15')")
                        db.execSQL("INSERT INTO `expected_payments` VALUES (1, 'EXPECTED_EXPENSE', 'Kiran', 500.0, 0.0, '2026-12-22', 'ONE_TIME', 1, 'PENDING', '', NULL, 0, '2026-12', '2026-12-02')")
                        db.execSQL("INSERT INTO `expected_payments` VALUES (2, 'EXPECTED_EXPENSE', 'kiran ', 500.0, 0.0, '2026-12-22', 'ONE_TIME', 1, 'PENDING', '', NULL, 0, '2026-12', '2026-12-02')")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val executor = Executors.newSingleThreadExecutor()
        val migratedDb = Room.databaseBuilder(context, DhamuDatabase::class.java, dbName)
            .setQueryExecutor(executor)
            .setTransactionExecutor(executor)
            .addMigrations(DhamuDatabase.MIGRATION_1_2, DhamuDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking(Dispatchers.IO) {
                withTimeout(30_000L) {
                    val rule = migratedDb.ruleSetDao().getActiveRuleSet()!!
                    assertEquals(17, rule.paymentDay1)
                    assertEquals(27, rule.paymentDay2)

                    val father = migratedDb.incomeDao().getSources().first()
                    assertEquals(17, father.paymentDay1)
                    assertEquals(27, father.paymentDay2)

                    val decEntry = migratedDb.incomeDao().getEntriesForMonth("2026-12").first()
                    assertEquals("2026-12-27", decEntry.expectedDateIso)
                    assertEquals(2350.0, decEntry.expectedAmount, 0.01)

                    // Historical RECEIVED entry keeps its date untouched
                    val novEntry = migratedDb.incomeDao().getEntriesForMonth("2026-11").first()
                    assertEquals("2026-11-07", novEntry.expectedDateIso)

                    // Canteen definition removed; future pending removed; historical PAID preserved
                    val defs = migratedDb.expenseDao().getDefinitions()
                    assertFalse(defs.any { it.name.equals("Canteen", ignoreCase = true) })
                    val occs = migratedDb.expenseDao().getAllOccurrences()
                    assertTrue(occs.any { it.title == "Canteen" && it.status == "PAID" && it.dueDateIso == "2026-12-01" })
                    assertFalse(occs.any { it.title == "Canteen" && it.status == "PENDING" && it.dueDateIso == "2099-01-15" })

                    // Duplicate expected payment cleaned up
                    assertEquals(1, migratedDb.expectedPaymentDao().getAll().size)
                }
            }
        } finally {
            migratedDb.close()
            executor.shutdownNow()
            context.deleteDatabase(dbName)
        }
    }
}

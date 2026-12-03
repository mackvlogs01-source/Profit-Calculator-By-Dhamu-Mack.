package com.example

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class RuntimeStabilityRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun concurrent_seeding_is_atomic_and_prevents_duplicates_on_api29() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, DhamuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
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
            assertEquals(8, db.expenseDao().getDefinitions().size)

            val decSnap = db.snapshotDao().getSnapshot("2026-12")!!
            val janSnap = db.snapshotDao().getSnapshot("2027-01")!!
            assertEquals(4850.0, decSnap.expectedIncome, 0.01)
            assertEquals(4225.0, decSnap.totalExpenses, 0.01)
            assertEquals(300.0, decSnap.finalSavings, 0.01)
            assertEquals(325.0, decSnap.allocatedExtraBudget, 0.01)

            assertEquals(4775.0, janSnap.expectedIncome, 0.01)
            assertEquals(2415.0, janSnap.totalExpenses, 0.01)
            assertEquals(1360.0, janSnap.finalSavings, 0.01)
            assertEquals(1000.0, janSnap.allocatedExtraBudget, 0.01)
        } finally {
            db.close()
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
    fun main_activity_renders_dashboard_ist_clock_profile_and_navigates_on_api29() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_owner_name", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextContains("Machhi Dharmendrakumar Shankarbhai")
        composeRule.onNodeWithTag("dashboard_ist_clock_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_ist_time_text").assertTextContains("IST", substring = true)

        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_income_card"))
        composeRule.onNodeWithTag("dashboard_income_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_expense_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_savings_card"))
        composeRule.onNodeWithTag("dashboard_savings_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_extra_card").assertIsDisplayed()

        // Open Profile page from Dashboard banner
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_profile_chip"))
        composeRule.onNodeWithTag("dashboard_profile_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_full_name")
            .assertIsDisplayed()
            .assertTextContains("Machhi Dharmendrakumar Shankarbhai")
        composeRule.onNodeWithTag("top_back_button").performClick()
        composeRule.waitForIdle()

        // Navigate through all top-level tabs cleanly on API 29
        composeRule.onNodeWithTag("nav_income").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_income_fab").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_expenses").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_expense_fab").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_rules").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_more").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_dashboard").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_add_expected_payment_button"))
        composeRule.onNodeWithTag("dashboard_add_expected_payment_button").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_balances_card"))
        composeRule.onNodeWithTag("dashboard_balances_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_expected_income_section"))
        composeRule.onNodeWithTag("dashboard_expected_income_section").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_expected_expense_section"))
        composeRule.onNodeWithTag("dashboard_expected_expense_section").assertIsDisplayed()

        // Navigate to Expected Payments screen and add an expected payment via UI
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_manage_expected_button"))
        composeRule.onNodeWithTag("dashboard_manage_expected_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_expected_payment_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ep_name_input").performTextInput("Kiran Bhai")
        composeRule.onNodeWithTag("ep_amount_input").performTextInput("1500")
        composeRule.onNodeWithTag("ep_save_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_back_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_income_card"))
        composeRule.onNodeWithTag("dashboard_income_card").assertIsDisplayed()
    }

    @Test
    fun expected_payments_never_count_pending_as_actual_and_prevent_duplicate_settlements() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, DhamuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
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

            // 1. Pending payments MUST NOT count toward Current Actual Balance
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

            // 2. Partial payment on Expected Income -> updates actual & remaining accurately & DueDateUrgency.PARTIAL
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

            // 3. Complete remaining income twice concurrently -> NO duplicate transactions + monthly recurrence queued
            val settleCalls = (1..3).map {
                async(Dispatchers.IO) {
                    repo.settleExpectedPayment(incId, paymentDelta = null, settlementDateIso = "2026-12-20")
                }
            }.awaitAll()
            assertEquals(1, settleCalls.count { it })
            val completedInc = db.expectedPaymentDao().getById(incId)!!
            assertEquals(ExpectedPaymentStatus.COMPLETED.name, completedInc.status)
            assertEquals(5000.0, db.incomeDao().getAllEntries().sumOf { it.actualReceivedAmount ?: 0.0 }, 0.01)

            // Next recurring Monthly Expected Income scheduled for 2027-01-20
            val nextMonthly = db.expectedPaymentDao().getAll().firstOrNull {
                it.personOrName == "Freelance Client" && it.expectedDateIso == "2027-01-20"
            }
            assertNotNull(nextMonthly)
            assertEquals(ExpectedPaymentStatus.PENDING.name, nextMonthly!!.status)

            // 4. Mark Expected Expense Paid twice -> only ONE expense transaction & next Custom 10d date 2026-12-25
            assertTrue(repo.settleExpectedPayment(expId, paymentDelta = null, settlementDateIso = "2026-12-15"))
            assertFalse(repo.settleExpectedPayment(expId, paymentDelta = null, settlementDateIso = "2026-12-15"))
            assertEquals(1200.0, db.expenseDao().getAllOccurrences().sumOf { it.amountPaid }, 0.01)
            val nextCustom = db.expectedPaymentDao().getAll().firstOrNull {
                it.personOrName == "Internet Recharge" && it.expectedDateIso == "2026-12-25"
            }
            assertNotNull(nextCustom)

            // 5. Reschedule & Delete
            repo.rescheduleExpectedPayment(nextCustom!!.id, "2026-12-28")
            assertEquals("2026-12-28", db.expectedPaymentDao().getById(nextCustom.id)!!.expectedDateIso)
            repo.deleteExpectedPayment(nextCustom.id)
            assertEquals(null, db.expectedPaymentDao().getById(nextCustom.id))
        } finally {
            db.close()
        }
    }

    @Test
    fun room_migration_1_to_2_preserves_existing_user_data_without_deletion() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v1_v2_test.db"
        context.deleteDatabase(dbName)

        // Create a v1 SQLite database manually with existing user records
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

        // Open with Room v2 + MIGRATION_1_2
        val migratedDb = Room.databaseBuilder(context, DhamuDatabase::class.java, dbName)
            .addMigrations(DhamuDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking {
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
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}

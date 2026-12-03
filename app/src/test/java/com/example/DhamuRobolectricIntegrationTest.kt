package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DatabaseSeeder
import com.example.data.local.DhamuDatabase
import com.example.data.local.FinancialRuleSetEntity
import com.example.data.repository.FinanceRepository
import com.example.domain.model.AppLanguage
import com.example.service.BackupManager
import com.example.service.PdfReportGenerator
import com.example.service.PdfReportInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class DhamuRobolectricIntegrationTest {

    @get:Rule
    val timeout: Timeout = Timeout(60, TimeUnit.SECONDS)

    private lateinit var context: Context
    private lateinit var executor: ExecutorService
    private lateinit var db: DhamuDatabase
    private lateinit var repo: FinanceRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        executor = Executors.newSingleThreadExecutor()
        db = Room.inMemoryDatabaseBuilder(context, DhamuDatabase::class.java)
            .setQueryExecutor(executor)
            .setTransactionExecutor(executor)
            .allowMainThreadQueries()
            .build()
        repo = FinanceRepository(db)
    }

    @After
    fun teardown() {
        db.close()
        executor.shutdownNow()
    }

    @Test
    fun seeded_database_matches_december_and_january_and_wallet_balance() = runBlocking(Dispatchers.IO) {
        withTimeout(30_000L) {
            DatabaseSeeder.seedInitialDataIfEmpty(db)
            val decSnap = db.snapshotDao().getSnapshot("2026-12")!!
            val janSnap = db.snapshotDao().getSnapshot("2027-01")!!
            val wallet = db.notificationAndWalletDao().getWalletBalance()!!

            assertEquals(4850.0, decSnap.expectedIncome, 0.01)
            assertEquals(3625.0, decSnap.totalExpenses, 0.01)
            assertEquals(600.0, decSnap.finalSavings, 0.01)
            assertEquals(625.0, decSnap.allocatedExtraBudget, 0.01)

            assertEquals(4775.0, janSnap.expectedIncome, 0.01)
            assertEquals(1795.0, janSnap.totalExpenses, 0.01)
            assertEquals(1980.0, janSnap.finalSavings, 0.01)
            assertEquals(1000.0, janSnap.allocatedExtraBudget, 0.01)

            assertEquals(2580.0, decSnap.finalSavings + janSnap.finalSavings, 0.01)
            assertEquals(400.0, wallet.openingCashBalance, 0.01)

            // Ensure Papa's recurring dates are 17th and 27th in every month without duplication
            val decIncomeEntries = db.incomeDao().getEntriesForMonth("2026-12")
            assertEquals(listOf("2026-12-17", "2026-12-27"), decIncomeEntries.map { it.expectedDateIso })
            val janIncomeEntries = db.incomeDao().getEntriesForMonth("2027-01")
            assertEquals(2, janIncomeEntries.size)
            assertEquals(listOf("2027-01-17", "2027-01-27"), janIncomeEntries.map { it.expectedDateIso })
            assertEquals(4775.0, janIncomeEntries.sumOf { it.expectedAmount }, 0.01)
        }
    }

    @Test
    fun carry_forward_unpaid_expenses_without_double_counting() = runBlocking(Dispatchers.IO) {
        withTimeout(30_000L) {
            DatabaseSeeder.seedInitialDataIfEmpty(db)
            val decExpensesBefore = db.expenseDao().getOccurrencesForMonth("2026-12").sumOf { it.amountDue }
            assertEquals(3625.0, decExpensesBefore, 0.01)

            val rasikbhai = db.expenseDao().getOccurrencesForMonth("2026-12").first { it.title == "Rasikbhai" }
            repo.updateExpenseOccurrence(
                rasikbhai.copy(
                    amountPaid = 0.0,
                    status = com.example.domain.model.ExpenseStatus.OVERDUE.name,
                    notes = "Carry test"
                )
            )

            // Carry unpaid Dec items to Jan
            repo.carryForwardUnpaidExpenses("2026-12", "2027-01")
            val decAfter = db.expenseDao().getOccurrencesForMonth("2026-12")
            val janAfter = db.expenseDao().getOccurrencesForMonth("2027-01")
            assertEquals(0, decAfter.size)
            assertTrue(janAfter.any { it.title == "Rasikbhai" && it.isCarriedForward })
        }
    }

    @Test
    fun historical_locked_reports_preserved_unless_forced() = runBlocking(Dispatchers.IO) {
        withTimeout(30_000L) {
            DatabaseSeeder.seedInitialDataIfEmpty(db)
            repo.toggleLockMonth("2026-12")
            val newRules = FinancialRuleSetEntity(
                versionNumber = 2,
                effectiveFromMonth = "2026-12",
                applyScope = "ALL_MONTHS",
                createdAtIso = "2026-12-03",
                savingsPercentage = 80.0
            )
            repo.saveNewRuleSetVersion(newRules, recalculateHistoricalReports = false)
            val decSnap = db.snapshotDao().getSnapshot("2026-12")!!
            assertEquals(1, decSnap.appliedRuleVersion)
            assertEquals(600.0, decSnap.finalSavings, 0.01)
        }
    }

    @Test
    fun json_backup_and_restore_and_csv_export() = runBlocking(Dispatchers.IO) {
        withTimeout(30_000L) {
            DatabaseSeeder.seedInitialDataIfEmpty(db)
            val backupJson = BackupManager.exportJsonString(db)
            assertTrue(backupJson.contains("Rasikbhai"))

            db.clearAllTables()
            assertTrue(db.snapshotDao().getAllSnapshots().isEmpty())

            val restoreResult = BackupManager.restoreFromJsonString(db, backupJson)
            assertTrue(restoreResult.isSuccess)
            assertEquals(4850.0, db.snapshotDao().getSnapshot("2026-12")!!.expectedIncome, 0.01)

            val csv = BackupManager.exportExcelCompatibleCsv(db)
            assertTrue(csv.startsWith("\uFEFF"))
            assertTrue(csv.contains("Rasikbhai"))
        }
    }

    @Test
    fun offline_gujarati_a4_pdf_generation() = runBlocking(Dispatchers.IO) {
        withTimeout(30_000L) {
            DatabaseSeeder.seedInitialDataIfEmpty(db)
            val decSnap = db.snapshotDao().getSnapshot("2026-12")!!
            val outFile = File(context.cacheDir, "test_gujarati_report.pdf")
            PdfReportGenerator.generatePdfFile(
                context = context,
                input = PdfReportInput(
                    title = "માસિક નાણાકીય રિપોર્ટ",
                    periodLabel = "ડિસેમ્બર 2026",
                    language = AppLanguage.GUJARATI,
                    snapshots = listOf(decSnap),
                    incomeEntries = db.incomeDao().getEntriesForMonth("2026-12"),
                    expenseOccurrences = db.expenseDao().getOccurrencesForMonth("2026-12"),
                    extraExpenses = emptyList(),
                    ruleSet = db.ruleSetDao().getActiveRuleSet(),
                    cumulativeSavingsTotal = 2580.0,
                    walletCashBalance = 400.0
                ),
                outputFile = outFile
            )
            assertTrue(outFile.exists())
            assertTrue(outFile.length() > 500)
            val header = outFile.readBytes().take(4).toByteArray().toString(Charsets.US_ASCII)
            assertEquals("%PDF", header)
        }
    }
}

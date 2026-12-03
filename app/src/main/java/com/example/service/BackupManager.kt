package com.example.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.example.data.local.CancelledTiffinLogEntity
import com.example.data.local.CustomRuleEntity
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
import com.example.data.local.WalletBalanceEntity
import com.example.domain.model.DateUtils
import com.example.domain.model.ExpectedPaymentStatus
import com.example.domain.model.ExpenseCategories
import com.example.domain.model.ExpenseType
import com.example.domain.model.IstClockUtils
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate

@Serializable
data class DhamuBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAtIso: String,
    val ruleSets: List<FinancialRuleSetEntity> = emptyList(),
    val customRules: List<CustomRuleEntity> = emptyList(),
    val incomeSources: List<IncomeSourceEntity> = emptyList(),
    val incomeEntries: List<IncomeEntryEntity> = emptyList(),
    val cancelledTiffinLogs: List<CancelledTiffinLogEntity> = emptyList(),
    val expenseDefinitions: List<ExpenseDefinitionEntity> = emptyList(),
    val expenseOccurrences: List<ExpenseOccurrenceEntity> = emptyList(),
    val extraExpenses: List<ExtraExpenseEntity> = emptyList(),
    val extraBudgetActions: List<ExtraBudgetActionEntity> = emptyList(),
    val monthlySnapshots: List<MonthlySnapshotEntity> = emptyList(),
    val notificationConfigs: List<NotificationConfigEntity> = emptyList(),
    val walletBalance: WalletBalanceEntity? = null,
    val expectedPayments: List<ExpectedPaymentEntity> = emptyList()
)

object BackupManager {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportJsonString(db: DhamuDatabase): String {
        val payload = DhamuBackupPayload(
            schemaVersion = 3,
            exportedAtIso = DateUtils.toIso(LocalDate.now()),
            ruleSets = db.ruleSetDao().getAllRuleSets(),
            customRules = db.customRuleDao().getAll(),
            incomeSources = db.incomeDao().getSources(),
            incomeEntries = db.incomeDao().getAllEntries(),
            cancelledTiffinLogs = db.incomeDao().getAllCancelledLogs(),
            expenseDefinitions = db.expenseDao().getDefinitions(),
            expenseOccurrences = db.expenseDao().getAllOccurrences(),
            extraExpenses = db.extraExpenseDao().getAllExtraExpenses(),
            extraBudgetActions = db.extraExpenseDao().getAllActions(),
            monthlySnapshots = db.snapshotDao().getAllSnapshots(),
            notificationConfigs = db.notificationAndWalletDao().getNotificationConfigs(),
            walletBalance = db.notificationAndWalletDao().getWalletBalance(),
            expectedPayments = db.expectedPaymentDao().getAll()
        )
        return json.encodeToString(payload)
    }

    suspend fun restoreFromJsonString(db: DhamuDatabase, rawJson: String): Result<Int> {
        return runCatching {
            val payload = json.decodeFromString<DhamuBackupPayload>(rawJson)
            require(payload.schemaVersion >= 1) { "Unsupported backup schema version" }
            db.withTransaction {
                db.ruleSetDao().deleteAll()
                db.customRuleDao().deleteAll()
                db.incomeDao().deleteAllEntries()
                db.incomeDao().deleteAllSources()
                db.incomeDao().deleteAllCancelledLogs()
                db.expenseDao().deleteAllOccurrences()
                db.expenseDao().deleteAllDefinitions()
                db.extraExpenseDao().deleteAllExtraExpenses()
                db.extraExpenseDao().deleteAllActions()
                db.snapshotDao().deleteAll()
                db.notificationAndWalletDao().deleteAllConfigs()
                db.notificationAndWalletDao().deleteAllWallets()
                db.expectedPaymentDao().deleteAll()

                val todayIso = DateUtils.toIso(IstClockUtils.todayIst())
                val filteredDefs = payload.expenseDefinitions.filterNot {
                    it.expenseType == ExpenseType.RECURRING.name &&
                        ExpenseCategories.isBlockedCanteen(it.name, it.category)
                }
                val filteredOccs = payload.expenseOccurrences.filterNot {
                    ExpenseCategories.isBlockedCanteen(it.title, it.category) &&
                        it.status == "PENDING" &&
                        it.dueDateIso >= todayIso
                }
                val seenExpectedKeys = HashSet<String>()
                val dedupedExpected = payload.expectedPayments.filter { ep ->
                    if (ep.status == ExpectedPaymentStatus.COMPLETED.name) {
                        true
                    } else {
                        val key = "${ep.paymentType}|${ep.personOrName.trim().lowercase()}|${ep.expectedDateIso}"
                        seenExpectedKeys.add(key)
                    }
                }

                payload.ruleSets.forEach { db.ruleSetDao().insertRuleSet(it) }
                payload.customRules.forEach { db.customRuleDao().insert(it) }
                payload.incomeSources.forEach { db.incomeDao().insertSource(it) }
                payload.incomeEntries.forEach { db.incomeDao().insertOrReplaceEntry(it) }
                payload.cancelledTiffinLogs.forEach { db.incomeDao().insertCancelledLog(it) }
                filteredDefs.forEach { db.expenseDao().insertDefinition(it) }
                filteredOccs.forEach { db.expenseDao().insertOrReplaceOccurrence(it) }
                payload.extraExpenses.forEach { db.extraExpenseDao().insertExtraExpense(it) }
                payload.extraBudgetActions.forEach { db.extraExpenseDao().insertAction(it) }
                payload.monthlySnapshots.forEach { db.snapshotDao().insertOrReplaceSnapshot(it) }
                payload.notificationConfigs.forEach { db.notificationAndWalletDao().insertOrReplaceConfig(it) }
                payload.walletBalance?.let { db.notificationAndWalletDao().insertOrReplaceWallet(it) }
                dedupedExpected.forEach { db.expectedPaymentDao().insertOrReplace(it) }
            }
            payload.monthlySnapshots.size + payload.incomeEntries.size + payload.expenseOccurrences.size + payload.expectedPayments.size
        }
    }

    /**
     * Generates UTF-8 with BOM CSV so Microsoft Excel & Google Sheets open Gujarati & ₹ cleanly.
     */
    suspend fun exportExcelCompatibleCsv(db: DhamuDatabase): String {
        val sb = StringBuilder()
        sb.append('\uFEFF') // UTF-8 BOM for Excel
        sb.appendLine("Section,Month,Date,Title,Category,Status,Expected/Due (INR),Received/Paid (INR),Notes")

        db.incomeDao().getAllEntries().forEach { inc ->
            sb.appendLine(
                listOf(
                    "Income",
                    inc.monthKey,
                    DateUtils.formatDisplay(inc.expectedDateIso),
                    csvEscape(inc.sourceName),
                    "Income",
                    inc.status,
                    inc.expectedAmount.toString(),
                    (inc.actualReceivedAmount ?: 0.0).toString(),
                    csvEscape(inc.notes)
                ).joinToString(",")
            )
        }

        db.expenseDao().getAllOccurrences().forEach { exp ->
            sb.appendLine(
                listOf(
                    "Expense (${exp.expenseType})",
                    exp.monthKey,
                    DateUtils.formatDisplay(exp.dueDateIso),
                    csvEscape(exp.title),
                    csvEscape(exp.category),
                    exp.status,
                    exp.amountDue.toString(),
                    exp.amountPaid.toString(),
                    csvEscape(exp.notes)
                ).joinToString(",")
            )
        }

        db.extraExpenseDao().getAllExtraExpenses().forEach { ex ->
            sb.appendLine(
                listOf(
                    "Extra Expense",
                    ex.monthKey,
                    DateUtils.formatDisplay(ex.dateIso),
                    csvEscape(ex.title),
                    csvEscape(ex.category),
                    "RECORDED",
                    ex.amount.toString(),
                    ex.amount.toString(),
                    csvEscape(ex.notes)
                ).joinToString(",")
            )
        }

        db.expectedPaymentDao().getAll().forEach { ep ->
            sb.appendLine(
                listOf(
                    if (ep.paymentType == "EXPECTED_INCOME") "Expected Income" else "Expected Expense",
                    ep.monthKey,
                    DateUtils.formatDisplay(ep.expectedDateIso),
                    csvEscape(ep.personOrName),
                    ep.frequency,
                    ep.status,
                    ep.amount.toString(),
                    ep.paidAmount.toString(),
                    csvEscape(ep.notes)
                ).joinToString(",")
            )
        }

        db.snapshotDao().getAllSnapshots().forEach { snap ->
            sb.appendLine(
                listOf(
                    "Monthly Summary",
                    snap.monthKey,
                    DateUtils.formatDisplay(snap.periodEndIso),
                    "Final Savings: ${snap.finalSavings} | Extra Budget: ${snap.allocatedExtraBudget}",
                    "Snapshot (Rule v${snap.appliedRuleVersion})",
                    if (snap.isLocked) "LOCKED" else "OPEN",
                    snap.expectedIncome.toString(),
                    snap.totalExpenses.toString(),
                    "Basic=${snap.basicSavings}; Adj=${snap.adjustmentTransferToSavings}; Overflow=${snap.overflowTransferToSavings}"
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return "\"$clean\""
    }

    fun writeAndShareFile(context: Context, fileName: String, content: String, mimeType: String) {
        try {
            val dir = File(context.cacheDir, "backups").apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeText(content, Charsets.UTF_8)
            val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Dhamu Budget Export - $fileName")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share Export").apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
        } catch (t: Throwable) {
            CrashLogger.recordError(context, "BackupManager", "Failed to share export file $fileName", t)
        }
    }
}

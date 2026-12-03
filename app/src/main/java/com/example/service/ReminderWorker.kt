package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.local.DatabaseSeeder
import com.example.data.local.DhamuDatabase
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.DateUtils
import com.example.domain.model.IstClockUtils
import com.example.domain.model.NotificationType
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            ReminderNotifier.ensureChannel(applicationContext)
            val db = DhamuDatabase.getInstance(applicationContext)
            DatabaseSeeder.seedInitialDataIfEmpty(db)
            val configs = db.notificationAndWalletDao().getNotificationConfigs().associateBy { it.typeId }
            val today = IstClockUtils.todayIst()
            val monthKey = DateUtils.monthKey(java.time.YearMonth.from(today))

            // Check upcoming income (including due today / within configured days)
            if (configs[NotificationType.UPCOMING_INCOME.id]?.enabled == true) {
                val daysBefore = (configs[NotificationType.UPCOMING_INCOME.id]?.daysBefore ?: 3).coerceAtLeast(0)
                val upcoming = db.incomeDao().getAllEntries().filter { entry ->
                    val d = DateUtils.parseDisplayOrIso(entry.expectedDateIso)
                    entry.status in listOf("EXPECTED", "PARTIAL") &&
                        d != null && !d.isBefore(today) && !d.isAfter(today.plusDays(daysBefore.toLong()))
                }
                if (upcoming.isNotEmpty()) {
                    val sum = upcoming.sumOf { it.expectedAmount }
                    val dueTodayCount = upcoming.count { DateUtils.parseDisplayOrIso(it.expectedDateIso) == today }
                    val prefix = if (dueTodayCount > 0) "$dueTodayCount due today! " else ""
                    ReminderNotifier.showNotification(
                        applicationContext,
                        1001,
                        "Upcoming Income Reminder",
                        "$prefix${upcoming.size} expected income(s) totaling ${CurrencyUtils.formatRupees(sum)}"
                    )
                }
            }

            // Check upcoming & overdue expenses in IST
            val expenses = db.expenseDao().getAllOccurrences()
            if (configs[NotificationType.OVERDUE_PAYMENT.id]?.enabled == true) {
                val overdue = expenses.filter { occ ->
                    val d = DateUtils.parseDisplayOrIso(occ.dueDateIso)
                    occ.status in listOf("PENDING", "PARTIAL", "OVERDUE") && d != null && d.isBefore(today)
                }
                if (overdue.isNotEmpty()) {
                    ReminderNotifier.showNotification(
                        applicationContext,
                        1002,
                        "Overdue Payments Alert",
                        "${overdue.size} overdue expense(s) totaling ${CurrencyUtils.formatRupees(overdue.sumOf { it.amountDue - it.amountPaid })}"
                    )
                }
            }

            if (configs[NotificationType.UPCOMING_EXPENSE.id]?.enabled == true) {
                val daysBefore = (configs[NotificationType.UPCOMING_EXPENSE.id]?.daysBefore ?: 3).coerceAtLeast(0)
                val dueSoon = expenses.filter { occ ->
                    val d = DateUtils.parseDisplayOrIso(occ.dueDateIso)
                    occ.status in listOf("PENDING", "PARTIAL") && d != null && !d.isBefore(today) && !d.isAfter(today.plusDays(daysBefore.toLong()))
                }
                if (dueSoon.isNotEmpty()) {
                    val dueTodayCount = dueSoon.count { DateUtils.parseDisplayOrIso(it.dueDateIso) == today }
                    val prefix = if (dueTodayCount > 0) "$dueTodayCount due today! " else ""
                    ReminderNotifier.showNotification(
                        applicationContext,
                        1003,
                        "Upcoming Expenses Due",
                        "$prefix${dueSoon.size} expense(s) due within $daysBefore day(s)"
                    )
                }
            }

            // Check Expected Payments due soon / today / overdue in IST
            val expectedPayments = db.expectedPaymentDao().getAll().filter { it.status != "COMPLETED" }
            if (expectedPayments.isNotEmpty() &&
                (configs[NotificationType.UPCOMING_EXPENSE.id]?.enabled == true ||
                    configs[NotificationType.UPCOMING_INCOME.id]?.enabled == true)
            ) {
                val dueOrOverdue = expectedPayments.filter { ep ->
                    val d = DateUtils.parseDisplayOrIso(ep.expectedDateIso)
                    d != null && !d.isAfter(today.plusDays(3))
                }
                if (dueOrOverdue.isNotEmpty()) {
                    val remainingSum = dueOrOverdue.sumOf { (it.amount - it.paidAmount).coerceAtLeast(0.0) }
                    val dueTodayCount = dueOrOverdue.count { DateUtils.parseDisplayOrIso(it.expectedDateIso) == today }
                    val prefix = if (dueTodayCount > 0) "$dueTodayCount due today! " else ""
                    ReminderNotifier.showNotification(
                        applicationContext,
                        1005,
                        "Expected Payments Reminder",
                        "$prefix${dueOrOverdue.size} expected payment(s) (${CurrencyUtils.formatRupees(remainingSum)} remaining)"
                    )
                }
            }

            // Check Extra Expense Budget Limits
            val snap = db.snapshotDao().getSnapshot(monthKey)
            if (snap != null && configs[NotificationType.EXTRA_BUDGET_LIMIT.id]?.enabled == true) {
                if (snap.actualExtraSpending > snap.freelySpendableBudget && snap.freelySpendableBudget > 0) {
                    ReminderNotifier.showNotification(
                        applicationContext,
                        1004,
                        "Protected Reserve Warning",
                        "Extra expenses (${CurrencyUtils.formatRupees(snap.actualExtraSpending)}) exceeded freely spendable limit (${CurrencyUtils.formatRupees(snap.freelySpendableBudget)})"
                    )
                }
            }

            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            CrashLogger.recordError(applicationContext, "ReminderWorker", "Reminder check failed", t)
            Result.retry()
        }
    }
}

object ReminderNotifier {
    private const val CHANNEL_ID = "dhamu_budget_reminders"
    private const val WORK_NAME = "dhamu_daily_reminder_check"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Dhamu Budget Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Offline reminders for income, expenses, savings milestones, and budget limits"
        }
        manager.createNotificationChannel(channel)
    }

    fun showNotification(context: Context, id: Int, title: String, message: String) {
        try {
            ensureChannel(context)
            val notifCompat = NotificationManagerCompat.from(context)
            if (!notifCompat.areNotificationsEnabled()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            // MUST use a monochrome vector drawable for smallIcon — adaptive mipmap icons crash SystemUI RemoteViews on Android 10 (API 29).
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_dhamu)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()
            notifCompat.notify(id, notification)
        } catch (t: Throwable) {
            CrashLogger.recordError(context, "ReminderNotifier", "Failed to post notification #$id", t)
        }
    }

    fun schedulePeriodicReminders(context: Context, enabled: Boolean) {
        try {
            if (!WorkManager.isInitialized()) return
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(12, TimeUnit.HOURS)
                .setInitialDelay(15, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        } catch (t: Throwable) {
            CrashLogger.recordError(context, "ReminderNotifier", "Failed to schedule periodic reminders", t)
        }
    }

    fun triggerImmediateCheck(context: Context) {
        try {
            if (!WorkManager.isInitialized()) return
            val request = OneTimeWorkRequestBuilder<ReminderWorker>().build()
            WorkManager.getInstance(context).enqueue(request)
        } catch (t: Throwable) {
            CrashLogger.recordError(context, "ReminderNotifier", "Failed to trigger immediate reminder check", t)
        }
    }
}

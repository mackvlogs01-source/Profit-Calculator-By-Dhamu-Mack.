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
import com.example.data.local.DhamuDatabase
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.DateUtils
import com.example.domain.model.NotificationType
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        ReminderNotifier.ensureChannel(applicationContext)
        val db = DhamuDatabase.getInstance(applicationContext)
        val configs = db.notificationAndWalletDao().getNotificationConfigs().associateBy { it.typeId }
        val today = LocalDate.now()
        val monthKey = DateUtils.monthKey(java.time.YearMonth.from(today))

        // Check upcoming income
        if (configs[NotificationType.UPCOMING_INCOME.id]?.enabled == true) {
            val daysBefore = configs[NotificationType.UPCOMING_INCOME.id]?.daysBefore ?: 1
            val upcoming = db.incomeDao().getAllEntries().filter { entry ->
                val d = DateUtils.parseDisplayOrIso(entry.expectedDateIso)
                entry.status == "EXPECTED" && d != null && !d.isBefore(today) && !d.isAfter(today.plusDays(daysBefore.toLong()))
            }
            if (upcoming.isNotEmpty()) {
                val sum = upcoming.sumOf { it.expectedAmount }
                ReminderNotifier.showNotification(
                    applicationContext,
                    1001,
                    "Upcoming Income Reminder",
                    "${upcoming.size} expected income(s) totaling ${CurrencyUtils.formatRupees(sum)}"
                )
            }
        }

        // Check upcoming & overdue expenses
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
            val daysBefore = configs[NotificationType.UPCOMING_EXPENSE.id]?.daysBefore ?: 1
            val dueSoon = expenses.filter { occ ->
                val d = DateUtils.parseDisplayOrIso(occ.dueDateIso)
                occ.status == "PENDING" && d != null && !d.isBefore(today) && !d.isAfter(today.plusDays(daysBefore.toLong()))
            }
            if (dueSoon.isNotEmpty()) {
                ReminderNotifier.showNotification(
                    applicationContext,
                    1003,
                    "Upcoming Expenses Due",
                    "${dueSoon.size} expense(s) due within $daysBefore day(s)"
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

        return Result.success()
    }
}

object ReminderNotifier {
    private const val CHANNEL_ID = "dhamu_budget_reminders"
    private const val WORK_NAME = "dhamu_daily_reminder_check"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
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
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    fun schedulePeriodicReminders(context: Context, enabled: Boolean) {
        runCatching {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(12, TimeUnit.HOURS).build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }

    fun triggerImmediateCheck(context: Context) {
        runCatching {
            val request = OneTimeWorkRequestBuilder<ReminderWorker>().build()
            WorkManager.getInstance(context).enqueue(request)
        }
    }
}

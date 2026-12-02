package com.example

import android.app.Application
import com.example.data.local.DhamuDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.repository.FinanceRepository
import com.example.service.ReminderNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class DhamuBudgetApp : Application() {
    val database: DhamuDatabase by lazy { DhamuDatabase.getInstance(this) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(this) }
    val repository: FinanceRepository by lazy { FinanceRepository(database, settingsDataStore) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        ReminderNotifier.ensureChannel(this)
        appScope.launch {
            repository.ensureSeeded()
            val prefs = settingsDataStore.preferences.first()
            ReminderNotifier.schedulePeriodicReminders(this@DhamuBudgetApp, prefs.notificationsMasterEnabled)
        }
    }
}

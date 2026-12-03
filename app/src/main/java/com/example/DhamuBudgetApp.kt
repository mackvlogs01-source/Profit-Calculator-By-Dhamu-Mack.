package com.example

import android.app.Application
import android.os.Build
import com.example.data.local.DhamuDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.repository.FinanceRepository
import com.example.service.CrashLogger
import com.example.service.ReminderNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class DhamuBudgetApp : Application() {
    val database: DhamuDatabase by lazy { DhamuDatabase.getInstance(this) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(this) }
    val repository: FinanceRepository by lazy { FinanceRepository(database, settingsDataStore) }

    val isRobolectricRuntime: Boolean
        get() = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            CrashLogger.recordError(
                this,
                "DhamuAppScope",
                "Uncaught application coroutine exception",
                throwable
            )
        }
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    override fun onCreate() {
        super.onCreate()
        CrashLogger.install(this)
        runCatching {
            ReminderNotifier.ensureChannel(this)
        }.onFailure { err ->
            CrashLogger.recordError(this, "DhamuBudgetApp", "Failed to create notification channel", err)
        }

        // Skip eager background IO seeding & WorkManager scheduling inside Robolectric unit tests
        // to avoid cross-test SQLite/DataStore lock contention; UI tests seed via DhamuViewModel.
        if (!isRobolectricRuntime) {
            appScope.launch {
                try {
                    repository.ensureSeeded()
                    val prefs = settingsDataStore.preferences.first()
                    ReminderNotifier.schedulePeriodicReminders(this@DhamuBudgetApp, prefs.notificationsMasterEnabled)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    CrashLogger.recordError(this@DhamuBudgetApp, "DhamuBudgetApp", "Startup initialization failed", t)
                }
            }
        }
    }
}

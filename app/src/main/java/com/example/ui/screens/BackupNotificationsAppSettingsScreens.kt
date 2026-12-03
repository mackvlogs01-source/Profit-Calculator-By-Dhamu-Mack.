package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RestorePage
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.NotificationConfigEntity
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppStrings
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.DateUtils
import com.example.domain.model.ThemeMode
import com.example.service.CrashLogger
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.DashboardUiState
import java.time.LocalDate

@Composable
fun BackupAndRestoreScreen(
    state: DashboardUiState,
    onExportJsonToUri: (Uri) -> Unit,
    onShareJson: () -> Unit,
    onRestoreJsonFromUri: (Uri) -> Unit,
    onExportCsvToUri: (Uri) -> Unit,
    onShareCsv: () -> Unit,
    onUpdateWalletBalance: (Double, Double, String) -> Unit
) {
    val strings = AppStrings.get(state.preferences.language)
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    val jsonSaveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(onExportJsonToUri)
    }
    val jsonOpenLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingRestoreUri = uri
    }
    val csvSaveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let(onExportCsvToUri)
    }

    var openingCashTxt by remember(state.walletBalance) { mutableStateOf(state.walletBalance.openingCashBalance.toInt().toString()) }
    var cashAdjTxt by remember(state.walletBalance) { mutableStateOf(state.walletBalance.currentCashAdjustment.toInt().toString()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(strings.backupRestore, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }

        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("JSON Backup & Restore", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("All data is stored locally in SQLite/Room and never transmitted automatically.", style = MaterialTheme.typography.bodySmall)
                    Button(
                        onClick = { jsonSaveLauncher.launch("DhamuBudget_Backup_${DateUtils.toIso(LocalDate.now())}.json") },
                        modifier = Modifier.fillMaxWidth().testTag("export_json_button")
                    ) {
                        Icon(Icons.Default.Backup, contentDescription = "Save Backup")
                        Spacer(Modifier.width(8.dp))
                        Text("Save JSON Backup to Device")
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onShareJson, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Share, contentDescription = "Share JSON")
                            Spacer(Modifier.width(6.dp))
                            Text("Share Backup")
                        }
                        OutlinedButton(
                            onClick = { jsonOpenLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier.weight(1f).testTag("restore_json_button")
                        ) {
                            Icon(Icons.Default.RestorePage, contentDescription = "Restore")
                            Spacer(Modifier.width(6.dp))
                            Text("Restore JSON")
                        }
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("CSV & Excel-Compatible Export", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Includes UTF-8 BOM so Gujarati & ₹ symbols open cleanly in Excel.", style = MaterialTheme.typography.bodySmall)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { csvSaveLauncher.launch("DhamuBudget_Export_${DateUtils.toIso(LocalDate.now())}.csv") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.TableChart, contentDescription = "Save CSV")
                            Spacer(Modifier.width(6.dp))
                            Text("Save CSV")
                        }
                        OutlinedButton(onClick = onShareCsv, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Share, contentDescription = "Share CSV")
                            Spacer(Modifier.width(6.dp))
                            Text("Share CSV")
                        }
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.handCashBalance, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Current Total: ${CurrencyUtils.formatRupees(state.walletBalance.openingCashBalance + state.walletBalance.currentCashAdjustment)} (Kept separate from monthly budgets)",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = openingCashTxt,
                            onValueChange = { openingCashTxt = it },
                            label = { Text("Opening Cash (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = cashAdjTxt,
                            onValueChange = { cashAdjTxt = it },
                            label = { Text("Adjustment (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = {
                            onUpdateWalletBalance(
                                openingCashTxt.toDoubleOrNull() ?: 400.0,
                                cashAdjTxt.toDoubleOrNull() ?: 0.0,
                                state.walletBalance.note
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(strings.save) }
                }
            }
        }
    }

    pendingRestoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            title = { Text("Confirm Backup Restore") },
            text = { Text("Restoring from backup will replace current local records with the backup file contents. Continue?") },
            confirmButton = {
                Button(onClick = {
                    onRestoreJsonFromUri(uri)
                    pendingRestoreUri = null
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { pendingRestoreUri = null }) { Text(strings.cancel) } }
        )
    }
}

@Composable
fun NotificationsScreen(
    state: DashboardUiState,
    onSetMasterEnabled: (Boolean) -> Unit,
    onUpdateConfig: (NotificationConfigEntity) -> Unit,
    onRunCheckNow: () -> Unit
) {
    val context = LocalContext.current
    val strings = AppStrings.get(state.preferences.language)
    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotifPermission = granted
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(strings.notifications, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }

        if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Notification permission is required to show offline payment reminders.", style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                            Text("Grant Notification Permission")
                        }
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Offline Reminders Master Switch", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Runs locally via WorkManager without internet", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = state.preferences.notificationsMasterEnabled, onCheckedChange = onSetMasterEnabled)
                }
            }
        }

        item {
            OutlinedButton(onClick = onRunCheckNow, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.NotificationsActive, contentDescription = "Test")
                Spacer(Modifier.width(8.dp))
                Text("Run Offline Reminder Check Now")
            }
        }

        items(state.notificationConfigs, key = { it.id }) { cfg ->
            var hourTxt by remember(cfg) { mutableStateOf(cfg.hour.toString().padStart(2, '0')) }
            var minTxt by remember(cfg) { mutableStateOf(cfg.minute.toString().padStart(2, '0')) }
            var daysTxt by remember(cfg) { mutableStateOf(cfg.daysBefore.toString()) }

            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(cfg.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Switch(checked = cfg.enabled, onCheckedChange = { onUpdateConfig(cfg.copy(enabled = it)) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = hourTxt,
                            onValueChange = {
                                hourTxt = it.filter(Char::isDigit).take(2)
                                hourTxt.toIntOrNull()?.let { h ->
                                    if (h in 0..23) onUpdateConfig(cfg.copy(hour = h))
                                }
                            },
                            label = { Text("Hour") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = minTxt,
                            onValueChange = {
                                minTxt = it.filter(Char::isDigit).take(2)
                                minTxt.toIntOrNull()?.let { m ->
                                    if (m in 0..59) onUpdateConfig(cfg.copy(minute = m))
                                }
                            },
                            label = { Text("Min") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = daysTxt,
                            onValueChange = {
                                daysTxt = it.filter(Char::isDigit).take(2)
                                daysTxt.toIntOrNull()?.let { d ->
                                    onUpdateConfig(cfg.copy(daysBefore = d))
                                }
                            },
                            label = { Text("Days Prior") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AppSettingsScreen(
    state: DashboardUiState,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetStartMonth: (String) -> Unit,
    onSetPin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onSetBiometric: (Boolean) -> Unit,
    onResetAllData: () -> Unit
) {
    val context = LocalContext.current
    val strings = AppStrings.get(state.preferences.language)
    var startMonthTxt by remember(state.preferences.defaultStartMonth) { mutableStateOf(state.preferences.defaultStartMonth) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showCrashLogs by remember { mutableStateOf(false) }
    var crashLogText by remember { mutableStateOf(CrashLogger.readLogs(context)) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(strings.appSettings, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }

        // Language Selection
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Language / ભાષા / भाषा", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AppLanguage.entries) { lang ->
                            FilterChip(
                                selected = state.preferences.language == lang,
                                onClick = { onSetLanguage(lang) },
                                label = { Text(lang.displayName) },
                                modifier = Modifier.testTag("lang_chip_${lang.code}")
                            )
                        }
                    }
                }
            }
        }

        // Theme Mode
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Appearance (Light / Dark)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ThemeMode.entries) { mode ->
                            FilterChip(
                                selected = state.preferences.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(mode.name) }
                            )
                        }
                    }
                }
            }
        }

        // Default Tracking Start Month
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Financial Tracking Defaults", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Default Currency: Indian Rupee (₹) • Date Format: DD-MM-YYYY", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = startMonthTxt,
                            onValueChange = { startMonthTxt = it },
                            label = { Text("Start Month (YYYY-MM)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Button(onClick = { onSetStartMonth(startMonthTxt) }) { Text(strings.save) }
                    }
                }
            }
        }

        // PIN & Biometric Security
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Security (PIN & Biometric)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (state.preferences.pinEnabled) "PIN Lock Active" else "PIN Lock Disabled")
                        if (state.preferences.pinEnabled) {
                            OutlinedButton(onClick = onDisablePin) { Text("Disable PIN") }
                        } else {
                            Button(onClick = { showPinDialog = true }) { Text("Set PIN") }
                        }
                    }
                    if (state.preferences.pinEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Biometric Unlock (Fingerprint / Face)")
                            Switch(checked = state.preferences.biometricEnabled, onCheckedChange = onSetBiometric)
                        }
                    }
                }
            }
        }

        // Offline Diagnostics & Crash Logs
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Diagnostics & Crash Logs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        if (crashLogText.isBlank()) "No fatal crashes or runtime errors recorded."
                        else "Local runtime error log available (${crashLogText.length} chars).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                crashLogText = CrashLogger.readLogs(context)
                                showCrashLogs = !showCrashLogs
                            },
                            modifier = Modifier.weight(1f).testTag("toggle_crash_logs_button")
                        ) {
                            Text(if (showCrashLogs) "Hide Logs" else "View Logs")
                        }
                        if (crashLogText.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    CrashLogger.clearLogs(context)
                                    crashLogText = ""
                                    showCrashLogs = false
                                },
                                modifier = Modifier.weight(1f).testTag("clear_crash_logs_button")
                            ) {
                                Text("Clear Logs")
                            }
                        }
                    }
                    if (showCrashLogs && crashLogText.isNotBlank()) {
                        Text(
                            text = crashLogText.takeLast(3000),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                }
            }
        }

        // Reset All Data
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Danger Zone", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                    Text("Reset all local records back to the preloaded December 2026 and January 2027 baseline.", style = MaterialTheme.typography.bodySmall)
                    Button(
                        onClick = { showResetConfirm = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Reset Database to Defaults")
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        var newPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Set 4-6 Digit PIN") },
            text = {
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) newPin = it },
                    label = { Text("PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
            },
            confirmButton = {
                Button(
                    enabled = newPin.length >= 4,
                    onClick = {
                        onSetPin(newPin)
                        showPinDialog = false
                    }
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(strings.confirmDeleteTitle) },
            text = { Text("This will permanently erase your custom entries and restore initial December 2026 & January 2027 records.") },
            confirmButton = {
                Button(
                    onClick = {
                        onResetAllData()
                        showResetConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Reset Everything") }
            },
            dismissButton = { TextButton(onClick = { showResetConfirm = false }) { Text(strings.cancel) } }
        )
    }
}

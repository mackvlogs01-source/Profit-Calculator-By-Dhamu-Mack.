package com.example

import android.os.Build
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.model.AppStrings
import com.example.service.BiometricHelper
import com.example.ui.navigation.AppSettingsRoute
import com.example.ui.navigation.BackupRoute
import com.example.ui.navigation.CalendarRoute
import com.example.ui.navigation.DashboardRoute
import com.example.ui.navigation.ExpectedPaymentsRoute
import com.example.ui.navigation.ExpenseRoute
import com.example.ui.navigation.ExtraExpenseRoute
import com.example.ui.navigation.HistoryRoute
import com.example.ui.navigation.IncomeRoute
import com.example.ui.navigation.MoreHubRoute
import com.example.ui.navigation.NotificationsRoute
import com.example.ui.navigation.PdfReportsRoute
import com.example.ui.navigation.ProfileRoute
import com.example.ui.navigation.RulesRoute
import com.example.ui.navigation.SavingsRoute
import com.example.ui.navigation.SimulatorRoute
import com.example.ui.screens.AppLanguageStateWrapper
import com.example.ui.screens.AppSettingsScreen
import com.example.ui.screens.BackupAndRestoreScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExpectedPaymentsScreen
import com.example.ui.screens.ExpenseManagerScreen
import com.example.ui.screens.ExtraExpenseManagerScreen
import com.example.ui.screens.FinancialSimulatorScreen
import com.example.ui.screens.IncomeManagerScreen
import com.example.ui.screens.MonthlyCalendarScreen
import com.example.ui.screens.MoreHubScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PdfReportsScreen
import com.example.ui.screens.PinLockScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RulesAndSettingsScreen
import com.example.ui.screens.SavingsManagerScreen
import com.example.ui.screens.TransactionHistoryScreen
import com.example.ui.theme.DhamuBudgetTheme
import com.example.ui.viewmodel.DhamuViewModel
import androidx.activity.compose.setContent
import java.time.ZonedDateTime

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: DhamuViewModel = viewModel()
            val state by vm.uiState.collectAsStateWithLifecycle()
            val istNow by vm.istNow.collectAsStateWithLifecycle()
            val isUnlocked by vm.isUnlocked.collectAsStateWithLifecycle()
            val pdfState by vm.pdfState.collectAsStateWithLifecycle()
            val statusMsg by vm.statusMessage.collectAsStateWithLifecycle()
            val allIncomes by vm.allIncomeEntriesFlow.collectAsStateWithLifecycle()
            val allExpenses by vm.allExpenseOccurrencesFlow.collectAsStateWithLifecycle()
            val allExtras by vm.allExtraExpensesFlow.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current

            LaunchedEffect(lifecycleOwner, vm) {
                lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    vm.refreshIstNow()
                    if (!Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
                        while (isActive) {
                            delay(1000L)
                            vm.refreshIstNow()
                        }
                    }
                }
            }

            DhamuBudgetTheme(
                themeMode = state.preferences.themeMode,
                language = state.preferences.language
            ) {
                val strings = AppStrings.get(state.preferences.language)

                if (!isUnlocked && state.preferences.pinEnabled) {
                    PinLockScreen(
                        title = strings.unlockTitle,
                        enterPinLabel = strings.enterPin,
                        biometricLabel = strings.unlockWithBiometric,
                        biometricEnabled = state.preferences.biometricEnabled && BiometricHelper.canAuthenticate(this),
                        onVerifyPin = { vm.verifyPinAndUnlock(it) },
                        onTriggerBiometric = {
                            BiometricHelper.authenticate(
                                activity = this,
                                title = strings.unlockTitle,
                                subtitle = strings.appSubtitle,
                                negativeButtonText = strings.cancel,
                                onSuccess = { vm.unlockWithBiometric() },
                                onError = {}
                            )
                        }
                    )
                } else {
                    DhamuMainScaffold(
                        vm = vm,
                        state = state,
                        istNow = istNow,
                        pdfState = pdfState,
                        statusMsg = statusMsg,
                        allIncomes = allIncomes,
                        allExpenses = allExpenses,
                        allExtras = allExtras
                    )
                }
            }
        }
    }
}

private data class BottomTab(
    val label: String,
    val icon: ImageVector,
    val route: Any,
    val tag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DhamuMainScaffold(
    vm: DhamuViewModel,
    state: com.example.ui.viewmodel.DashboardUiState,
    istNow: ZonedDateTime,
    pdfState: com.example.ui.viewmodel.PdfPreviewState,
    statusMsg: String?,
    allIncomes: List<com.example.data.local.IncomeEntryEntity>,
    allExpenses: List<com.example.data.local.ExpenseOccurrenceEntity>,
    allExtras: List<com.example.data.local.ExtraExpenseEntity>
) {
    val strings = AppStrings.get(state.preferences.language)
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMsg) {
        if (!statusMsg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(statusMsg)
            vm.clearStatusMessage()
        }
    }

    val topLevelTabs = listOf(
        BottomTab(strings.dashboard, Icons.Default.Dashboard, DashboardRoute, "nav_dashboard"),
        BottomTab(strings.income, Icons.Default.ArrowDownward, IncomeRoute, "nav_income"),
        BottomTab(strings.expenses, Icons.Default.ArrowUpward, ExpenseRoute, "nav_expenses"),
        BottomTab(strings.rulesAndSettings.split(" ").first(), Icons.Default.Tune, RulesRoute, "nav_rules"),
        BottomTab(strings.moreMenu, Icons.Default.Apps, MoreHubRoute, "nav_more")
    )

    val isTopLevel = currentDest == null ||
        currentDest.hasRoute<DashboardRoute>() ||
        currentDest.hasRoute<IncomeRoute>() ||
        currentDest.hasRoute<ExpenseRoute>() ||
        currentDest.hasRoute<RulesRoute>() ||
        currentDest.hasRoute<MoreHubRoute>()

    val currentTitle = when {
        currentDest?.hasRoute<ExpectedPaymentsRoute>() == true -> strings.expectedPayments
        currentDest?.hasRoute<SavingsRoute>() == true -> strings.savings
        currentDest?.hasRoute<ExtraExpenseRoute>() == true -> strings.extraExpenses
        currentDest?.hasRoute<CalendarRoute>() == true -> strings.calendar
        currentDest?.hasRoute<HistoryRoute>() == true -> strings.history
        currentDest?.hasRoute<SimulatorRoute>() == true -> strings.simulator
        currentDest?.hasRoute<PdfReportsRoute>() == true -> strings.pdfReports
        currentDest?.hasRoute<BackupRoute>() == true -> strings.backupRestore
        currentDest?.hasRoute<NotificationsRoute>() == true -> strings.notifications
        currentDest?.hasRoute<AppSettingsRoute>() == true -> strings.appSettings
        currentDest?.hasRoute<ProfileRoute>() == true -> strings.personalProfile
        else -> strings.appTitle
    }

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (!isTopLevel) {
                    TopAppBar(
                        title = { Text(currentTitle) },
                        navigationIcon = {
                            IconButton(
                                onClick = { navController.popBackStack() },
                                modifier = Modifier.testTag("top_back_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (!useRail && isTopLevel) {
                    NavigationBar {
                        topLevelTabs.forEach { tab ->
                            val selected = when (tab.route) {
                                is DashboardRoute -> currentDest?.hasRoute<DashboardRoute>() == true
                                is IncomeRoute -> currentDest?.hasRoute<IncomeRoute>() == true
                                is ExpenseRoute -> currentDest?.hasRoute<ExpenseRoute>() == true
                                is RulesRoute -> currentDest?.hasRoute<RulesRoute>() == true
                                is MoreHubRoute -> currentDest?.hasRoute<MoreHubRoute>() == true
                                else -> false
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && isTopLevel) {
                    NavigationRail {
                        topLevelTabs.forEach { tab ->
                            val selected = when (tab.route) {
                                is DashboardRoute -> currentDest?.hasRoute<DashboardRoute>() == true
                                is IncomeRoute -> currentDest?.hasRoute<IncomeRoute>() == true
                                is ExpenseRoute -> currentDest?.hasRoute<ExpenseRoute>() == true
                                is RulesRoute -> currentDest?.hasRoute<RulesRoute>() == true
                                is MoreHubRoute -> currentDest?.hasRoute<MoreHubRoute>() == true
                                else -> false
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = DashboardRoute
                    ) {
                        composable<DashboardRoute> {
                            DashboardScreen(
                                state = state,
                                istNow = istNow,
                                onPreviousMonth = { vm.shiftMonth(-1) },
                                onNextMonth = { vm.shiftMonth(1) },
                                onSelectMonth = { vm.selectMonth(it) },
                                onNavigate = { route ->
                                    if (route is IncomeRoute || route is ExpenseRoute || route is RulesRoute) {
                                        navigateTopLevel(route)
                                    } else {
                                        navController.navigate(route)
                                    }
                                },
                                onSaveExpectedPayment = { vm.saveExpectedPayment(it) },
                                onMarkExpectedSettled = { vm.markExpectedPaymentSettled(it) }
                            )
                        }
                        composable<ExpectedPaymentsRoute> {
                            ExpectedPaymentsScreen(
                                state = state,
                                todayIst = istNow.toLocalDate(),
                                onSaveExpectedPayment = { vm.saveExpectedPayment(it) },
                                onDeleteExpectedPayment = { vm.deleteExpectedPayment(it) },
                                onRescheduleExpectedPayment = { item, newIso -> vm.rescheduleExpectedPayment(item, newIso) },
                                onMarkSettled = { vm.markExpectedPaymentSettled(it) },
                                onRecordPartial = { item, amt -> vm.recordExpectedPartialPayment(item, amt) }
                            )
                        }
                        composable<IncomeRoute> {
                            IncomeManagerScreen(
                                state = state,
                                todayIst = istNow.toLocalDate(),
                                onPreviousMonth = { vm.shiftMonth(-1) },
                                onNextMonth = { vm.shiftMonth(1) },
                                onSelectMonth = { vm.selectMonth(it) },
                                onUpdateCancelledCount = { vm.updateCancelledTiffinsCount(it) },
                                onAddCancelledDateLog = { srcId, dateIso, count, note ->
                                    vm.addCancelledTiffinLog(srcId, dateIso, count, note)
                                },
                                onDeleteCancelledDateLog = { vm.deleteCancelledTiffinLog(it) },
                                onSaveSource = { vm.saveIncomeSource(it) },
                                onDeleteSource = { vm.deleteIncomeSource(it) },
                                onSaveEntry = { vm.saveIncomeEntry(it) },
                                onDeleteEntry = { vm.deleteIncomeEntry(it) }
                            )
                        }
                        composable<ExpenseRoute> {
                            ExpenseManagerScreen(
                                state = state,
                                todayIst = istNow.toLocalDate(),
                                onPreviousMonth = { vm.shiftMonth(-1) },
                                onNextMonth = { vm.shiftMonth(1) },
                                onSelectMonth = { vm.selectMonth(it) },
                                onSaveDefinition = { vm.saveExpenseDefinition(it) },
                                onTogglePauseDefinition = { vm.togglePauseExpense(it) },
                                onDeleteDefinition = { vm.deleteExpenseDefinition(it) },
                                onUpdateOccurrence = { vm.updateExpenseOccurrence(it) },
                                onMarkExpensePaid = { occ, paid, st, note -> vm.markExpensePaid(occ, paid, st, note) },
                                onDeleteOccurrence = { vm.deleteExpenseOccurrence(it) },
                                onCarryForwardUnpaid = { vm.carryForwardUnpaidToNextMonth() }
                            )
                        }
                        composable<SavingsRoute> {
                            SavingsManagerScreen(
                                state = state,
                                onPreviousMonth = { vm.shiftMonth(-1) },
                                onNextMonth = { vm.shiftMonth(1) },
                                onSelectMonth = { vm.selectMonth(it) },
                                onToggleMonthLock = { vm.toggleMonthLock(it) }
                            )
                        }
                        composable<ExtraExpenseRoute> {
                            ExtraExpenseManagerScreen(
                                state = state,
                                onPreviousMonth = { vm.shiftMonth(-1) },
                                onNextMonth = { vm.shiftMonth(1) },
                                onSelectMonth = { vm.selectMonth(it) },
                                onAddExtraExpense = { title, amt, date, cat, notes ->
                                    vm.addExtraExpense(title, amt, date, cat, notes)
                                },
                                onDeleteExtraExpense = { vm.deleteExtraExpense(it) },
                                onTransferUnusedToSavings = { vm.transferUnusedExtraToSavings(it) },
                                onCarryForwardUnused = { vm.carryForwardUnusedExtra(it) }
                            )
                        }
                        composable<RulesRoute> {
                            RulesAndSettingsScreen(
                                state = state,
                                onSaveNewRuleVersion = { rs, recalc, cb -> vm.saveNewRuleSetVersion(rs, recalc, cb) },
                                onActivateVersion = { vm.activateRuleSetVersion(it) },
                                onSaveCustomRule = { cr, cb -> vm.saveCustomRule(cr, cb) },
                                onDeleteCustomRule = { vm.deleteCustomRule(it) }
                            )
                        }
                        composable<MoreHubRoute> {
                            MoreHubScreen(
                                state = state,
                                onNavigate = { navController.navigate(it) }
                            )
                        }
                        composable<CalendarRoute> {
                            MonthlyCalendarScreen(
                                state = state,
                                onPreviousMonth = { vm.shiftMonth(-1) },
                                onNextMonth = { vm.shiftMonth(1) },
                                onSelectMonth = { vm.selectMonth(it) }
                            )
                        }
                        composable<HistoryRoute> {
                            TransactionHistoryScreen(
                                language = AppLanguageStateWrapper(state.preferences.language),
                                allIncomes = allIncomes,
                                allExpenses = allExpenses,
                                allExtras = allExtras
                            )
                        }
                        composable<SimulatorRoute> {
                            FinancialSimulatorScreen(state = state)
                        }
                        composable<PdfReportsRoute> {
                            PdfReportsScreen(
                                state = state,
                                pdfState = pdfState,
                                onGeneratePdf = { mode, s, e, sec -> vm.generatePdfReport(mode, s, e, sec) },
                                onDownloadPdf = { vm.downloadGeneratedPdfToDownloads() }
                            )
                        }
                        composable<BackupRoute> {
                            BackupAndRestoreScreen(
                                state = state,
                                onExportJsonToUri = { vm.exportBackupJsonToUri(it) },
                                onShareJson = { vm.shareBackupJson() },
                                onRestoreJsonFromUri = { vm.restoreBackupJsonFromUri(it) },
                                onExportCsvToUri = { vm.exportCsvToUri(it) },
                                onShareCsv = { vm.shareCsv() },
                                onUpdateWalletBalance = { open, adj, note -> vm.updateWalletBalance(open, adj, note) }
                            )
                        }
                        composable<NotificationsRoute> {
                            NotificationsScreen(
                                state = state,
                                onSetMasterEnabled = { vm.setMasterNotifications(it) },
                                onUpdateConfig = { vm.updateNotificationConfig(it) },
                                onRunCheckNow = { vm.triggerNotificationCheckNow() }
                            )
                        }
                        composable<AppSettingsRoute> {
                            AppSettingsScreen(
                                state = state,
                                onSetLanguage = { vm.setLanguage(it) },
                                onSetThemeMode = { vm.setThemeMode(it) },
                                onSetStartMonth = { vm.setDefaultStartMonth(it) },
                                onSetPin = { vm.setPin(it) },
                                onDisablePin = { vm.disablePin() },
                                onSetBiometric = { vm.setBiometricEnabled(it) },
                                onResetAllData = { vm.resetAllDataToDefaults() }
                            )
                        }
                        composable<ProfileRoute> {
                            ProfileScreen(
                                state = state,
                                istNow = istNow,
                                onUpdateFullName = { vm.setFullName(it) },
                                onToggleMasterNotifications = { vm.setMasterNotifications(it) },
                                onNavigate = { navController.navigate(it) }
                            )
                        }
                    }
                }
            }
        }
    }
}

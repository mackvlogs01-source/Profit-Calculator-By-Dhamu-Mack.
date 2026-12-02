package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppStrings
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.DateUtils
import com.example.ui.components.AllocationDonutChart
import com.example.ui.components.MonthYearSelectorBar
import com.example.ui.components.MonthlyBarComparisonChart
import com.example.ui.components.SectionMetricCard
import com.example.ui.components.WarningBanner
import com.example.ui.navigation.AppSettingsRoute
import com.example.ui.navigation.BackupRoute
import com.example.ui.navigation.CalendarRoute
import com.example.ui.navigation.ExpenseRoute
import com.example.ui.navigation.ExtraExpenseRoute
import com.example.ui.navigation.HistoryRoute
import com.example.ui.navigation.IncomeRoute
import com.example.ui.navigation.NotificationsRoute
import com.example.ui.navigation.PdfReportsRoute
import com.example.ui.navigation.RulesRoute
import com.example.ui.navigation.SavingsRoute
import com.example.ui.navigation.SimulatorRoute
import com.example.ui.theme.BrandEmerald
import com.example.ui.theme.BrandEmeraldLight
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.DashboardUiState

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonth: (String) -> Unit,
    onNavigate: (Any) -> Unit
) {
    val strings = AppStrings.get(state.preferences.language)
    val fin = LocalFinanceColors.current
    val snap = state.currentSnapshot
    val prevSnap = state.previousSnapshot

    val incomeTotal = snap?.expectedIncome ?: state.incomeEntries.sumOf { it.expectedAmount }
    val receivedTotal = snap?.actualReceivedIncome ?: state.incomeEntries.sumOf { it.actualReceivedAmount ?: 0.0 }
    val expenseTotal = snap?.totalExpenses ?: state.expenseOccurrences.filter { it.status != "CANCELLED" }.sumOf { it.amountDue }
    val paidExpenseTotal = snap?.paidExpenses ?: state.expenseOccurrences.sumOf { it.amountPaid }
    val finalSavings = snap?.finalSavings ?: (state.liveSavingsBreakdown?.finalSavings ?: 0.0)
    val extraAlloc = snap?.allocatedExtraBudget ?: (state.liveSavingsBreakdown?.allocatedExtraBudget ?: 0.0)
    val extraSpent = snap?.actualExtraSpending ?: state.extraExpenses.sumOf { it.amount }
    val remainingBal = snap?.remainingBalance ?: (incomeTotal - expenseTotal)
    val deficit = snap?.deficitAmount ?: if (remainingBal < 0) -remainingBal else 0.0
    val walletCash = state.walletBalance.openingCashBalance + state.walletBalance.currentCashAdjustment

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = strings.appTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${strings.appSubtitle} • Rule v${state.activeRuleSet.versionNumber}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AssistChip(
                    onClick = { onNavigate(AppSettingsRoute) },
                    label = {
                        Text(
                            "${strings.handCashBalance.take(12)}: ${CurrencyUtils.formatRupees(walletCash)}",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.AccountBalanceWallet, contentDescription = "Cash", modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("wallet_cash_chip")
                )
            }
        }

        item {
            MonthYearSelectorBar(
                monthKey = state.selectedMonthKey,
                language = state.preferences.language,
                onPreviousMonth = onPreviousMonth,
                onNextMonth = onNextMonth,
                onSelectMonth = onSelectMonth
            )
        }

        if (deficit > 0.0) {
            item {
                WarningBanner("${strings.deficit}: ${CurrencyUtils.formatRupees(deficit)} — ${strings.insufficientFundsWarning}")
            }
        }

        // Hero Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(BrandEmerald, BrandEmeraldLight)))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (deficit > 0.0) strings.deficit else strings.remainingBalance,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Text(
                                text = CurrencyUtils.formatRupees(if (deficit > 0.0) -deficit else remainingBal),
                                style = MaterialTheme.typography.displaySmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.16f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    strings.cumulativeSavings,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                                Text(
                                    CurrencyUtils.formatRupees(state.cumulativeSavings),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = Color(0xFFFDE68A),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    val periodStart = snap?.periodStartIso ?: DateUtils.toIso(DateUtils.financialPeriodForMonth(state.selectedMonthKey).first)
                    val periodEnd = snap?.periodEndIso ?: DateUtils.toIso(DateUtils.financialPeriodForMonth(state.selectedMonthKey).second)
                    Text(
                        text = "${DateUtils.formatDisplay(periodStart)} – ${DateUtils.formatDisplay(periodEnd)} • ${strings.cancelledTiffins}: ${snap?.cancelledTiffins ?: 0}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }
        }

        // 4 Primary Section Cards (2x2 Grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionMetricCard(
                        title = strings.income,
                        amount = incomeTotal,
                        subtitle = "${strings.received}: ${CurrencyUtils.formatRupees(receivedTotal)}",
                        accentColor = fin.income,
                        containerColor = fin.incomeContainer,
                        icon = Icons.Default.ArrowDownward,
                        onClick = { onNavigate(IncomeRoute) },
                        testTag = "dashboard_income_card",
                        modifier = Modifier.weight(1f)
                    )
                    SectionMetricCard(
                        title = strings.expenses,
                        amount = expenseTotal,
                        subtitle = "${strings.paid}: ${CurrencyUtils.formatRupees(paidExpenseTotal)}",
                        accentColor = fin.expense,
                        containerColor = fin.expenseContainer,
                        icon = Icons.Default.ArrowUpward,
                        onClick = { onNavigate(ExpenseRoute) },
                        testTag = "dashboard_expense_card",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionMetricCard(
                        title = strings.savings,
                        amount = finalSavings,
                        subtitle = "${strings.basicSavings}: ${CurrencyUtils.formatRupees(snap?.basicSavings ?: 0.0)}",
                        accentColor = fin.savings,
                        containerColor = fin.savingsContainer,
                        icon = Icons.Default.Savings,
                        onClick = { onNavigate(SavingsRoute) },
                        testTag = "dashboard_savings_card",
                        modifier = Modifier.weight(1f)
                    )
                    SectionMetricCard(
                        title = strings.extraExpenses,
                        amount = extraAlloc,
                        subtitle = "${strings.actualExtraSpent}: ${CurrencyUtils.formatRupees(extraSpent)}",
                        accentColor = fin.extra,
                        containerColor = fin.extraContainer,
                        icon = Icons.Default.ShoppingBag,
                        onClick = { onNavigate(ExtraExpenseRoute) },
                        testTag = "dashboard_extra_card",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Quick Tools Carousel
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val quickItems = listOf(
                    Triple(strings.simulator, Icons.Default.Calculate, SimulatorRoute),
                    Triple(strings.pdfReports, Icons.Default.PictureAsPdf, PdfReportsRoute),
                    Triple(strings.calendar, Icons.Default.CalendarMonth, CalendarRoute),
                    Triple(strings.history, Icons.Default.History, HistoryRoute),
                    Triple(strings.backupRestore, Icons.Default.Backup, BackupRoute)
                )
                items(quickItems) { (label, icon, route) ->
                    AssistChip(
                        onClick = { onNavigate(route) },
                        label = { Text(label) },
                        leadingIcon = { Icon(icon, contentDescription = label, modifier = Modifier.size(16.dp)) }
                    )
                }
            }
        }

        // Allocation Donut Chart
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Monthly Allocation Breakdown", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    AllocationDonutChart(expenses = expenseTotal, savings = finalSavings, extraBudget = extraAlloc)
                }
            }
        }

        // Previous Month Comparison Bar Chart
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.previousMonthComparison, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val chartSnaps = if (state.allSnapshots.isNotEmpty()) {
                        state.allSnapshots.takeLast(4)
                    } else listOfNotNull(prevSnap, snap)

                    if (chartSnaps.isEmpty()) {
                        Text("No comparison snapshots yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        MonthlyBarComparisonChart(
                            labels = chartSnaps.map { it.monthKey },
                            incomeValues = chartSnaps.map { it.expectedIncome },
                            expenseValues = chartSnaps.map { it.totalExpenses },
                            savingsValues = chartSnaps.map { it.finalSavings }
                        )
                    }
                }
            }
        }

        // Upcoming Payments
        item {
            val upcoming = state.expenseOccurrences.filter { it.status == "PENDING" || it.status == "OVERDUE" }.take(5)
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.upcomingPayments, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "View All",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onNavigate(ExpenseRoute) }
                        )
                    }
                    if (upcoming.isEmpty()) {
                        Text("All expenses settled for this month.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        upcoming.forEach { occ ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(occ.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${DateUtils.formatDisplay(occ.dueDateIso)} • ${occ.status}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    CurrencyUtils.formatRupees(occ.amountDue - occ.amountPaid),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = fin.expense
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MoreHubScreen(
    state: DashboardUiState,
    onNavigate: (Any) -> Unit
) {
    val strings = AppStrings.get(state.preferences.language)
    val fin = LocalFinanceColors.current

    data class HubEntry(
        val title: String,
        val subtitle: String,
        val icon: ImageVector,
        val tint: Color,
        val route: Any
    )

    val entries = listOf(
        HubEntry(strings.savings, "Rules 1–5 audit & cumulative tracker", Icons.Default.Savings, fin.savings, SavingsRoute),
        HubEntry(strings.extraExpenses, "Budget, ₹150 reserve & spendable", Icons.Default.ShoppingBag, fin.extra, ExtraExpenseRoute),
        HubEntry(strings.rulesAndSettings, "15 editable rules, IF/THEN & versions", Icons.Default.Tune, MaterialTheme.colorScheme.primary, RulesRoute),
        HubEntry(strings.calendar, "Daily income & expense calendar", Icons.Default.CalendarMonth, fin.income, CalendarRoute),
        HubEntry(strings.history, "Searchable & filterable ledger", Icons.Default.History, MaterialTheme.colorScheme.secondary, HistoryRoute),
        HubEntry(strings.simulator, "Best / worst / annual what-if engine", Icons.Default.Calculate, fin.savings, SimulatorRoute),
        HubEntry(strings.pdfReports, "A4 Gujarati Unicode PDF, print & share", Icons.Default.PictureAsPdf, fin.expense, PdfReportsRoute),
        HubEntry(strings.backupRestore, "JSON backup, Excel CSV & wallet cash", Icons.Default.Backup, MaterialTheme.colorScheme.primary, BackupRoute),
        HubEntry(strings.notifications, "7 offline configurable reminder rules", Icons.Default.Notifications, fin.extra, NotificationsRoute),
        HubEntry(strings.appSettings, "Gujarati/Hindi/English, theme, PIN", Icons.Default.Settings, MaterialTheme.colorScheme.onSurfaceVariant, AppSettingsRoute)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(strings.moreMenu, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        items(entries) { entry ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate(entry.route) }
                    .testTag("hub_item_${entry.title}"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(entry.tint.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(entry.icon, contentDescription = entry.title, tint = entry.tint)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(entry.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Open", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun PinLockScreen(
    title: String,
    enterPinLabel: String,
    biometricLabel: String,
    biometricEnabled: Boolean,
    onVerifyPin: (String) -> Boolean,
    onTriggerBiometric: () -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    Icons.Default.Lock,
                    contentDescription = "Locked",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pinInput = it },
                    label = { Text(enterPinLabel) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pin_lock_input")
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        if (!onVerifyPin(pinInput)) {
                            errorMsg = "Incorrect PIN. Please try again."
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("pin_unlock_button")
                ) {
                    Text("Unlock")
                }
                if (biometricEnabled) {
                    OutlinedButton(
                        onClick = onTriggerBiometric,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = "Biometric")
                        Spacer(Modifier.width(8.dp))
                        Text(biometricLabel)
                    }
                }
            }
        }
    }
}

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ExpectedPaymentEntity
import com.example.domain.model.AppStrings
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.DateUtils
import com.example.domain.model.DueDateTracker
import com.example.domain.model.ExpectedPaymentStatus
import com.example.domain.model.ExpectedPaymentType
import com.example.domain.model.IstClockUtils
import com.example.ui.components.AllocationDonutChart
import com.example.ui.components.DueDateStatusPill
import com.example.ui.components.ExpectedPaymentFormDialog
import com.example.ui.components.MonthYearSelectorBar
import com.example.ui.components.MonthlyBarComparisonChart
import com.example.ui.components.SectionMetricCard
import com.example.ui.components.WarningBanner
import com.example.ui.navigation.AppSettingsRoute
import com.example.ui.navigation.BackupRoute
import com.example.ui.navigation.CalendarRoute
import com.example.ui.navigation.ExpectedPaymentsRoute
import com.example.ui.navigation.ExpenseRoute
import com.example.ui.navigation.ExtraExpenseRoute
import com.example.ui.navigation.HistoryRoute
import com.example.ui.navigation.IncomeRoute
import com.example.ui.navigation.NotificationsRoute
import com.example.ui.navigation.PdfReportsRoute
import com.example.ui.navigation.ProfileRoute
import com.example.ui.navigation.RulesRoute
import com.example.ui.navigation.SavingsRoute
import com.example.ui.navigation.SimulatorRoute
import com.example.ui.theme.BrandEmerald
import com.example.ui.theme.BrandEmeraldLight
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.DashboardUiState
import java.time.LocalDate
import java.time.ZonedDateTime

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    istNow: ZonedDateTime = IstClockUtils.nowIst(),
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonth: (String) -> Unit,
    onNavigate: (Any) -> Unit,
    onSaveExpectedPayment: (ExpectedPaymentEntity) -> Unit = {},
    onMarkExpectedSettled: (ExpectedPaymentEntity) -> Unit = {}
) {
    val strings = AppStrings.get(state.preferences.language)
    val fin = LocalFinanceColors.current
    val snap = state.currentSnapshot
    val prevSnap = state.previousSnapshot
    val istDate = istNow.toLocalDate()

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
    val expectedSummary = state.expectedSummary
    var showAddExpectedDialog by remember { mutableStateOf(false) }

    val chronologicalExpectedIncome = remember(state.expectedPayments) {
        state.expectedPayments
            .filter {
                it.paymentType == ExpectedPaymentType.EXPECTED_INCOME.name &&
                    it.status != ExpectedPaymentStatus.COMPLETED.name
            }
            .sortedWith(compareBy<ExpectedPaymentEntity> {
                DateUtils.parseDisplayOrIso(it.expectedDateIso) ?: LocalDate.MAX
            }.thenBy { it.expectedDateIso })
    }
    val chronologicalExpectedExpenses = remember(state.expectedPayments) {
        state.expectedPayments
            .filter {
                it.paymentType == ExpectedPaymentType.EXPECTED_EXPENSE.name &&
                    it.status != ExpectedPaymentStatus.COMPLETED.name
            }
            .sortedWith(compareBy<ExpectedPaymentEntity> {
                DateUtils.parseDisplayOrIso(it.expectedDateIso) ?: LocalDate.MAX
            }.thenBy { it.expectedDateIso })
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dashboard_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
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

                // Personal Profile Banner on Dashboard
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onNavigate(ProfileRoute) }
                        .testTag("dashboard_profile_chip"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = strings.personalProfile,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = state.preferences.fullName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("dashboard_owner_name")
                            )
                        }
                        Text(
                            text = strings.profile,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Live IST Date, Day & Time Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_ist_clock_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = strings.istTimezoneLabel,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "${IstClockUtils.formatWeekday(istDate.dayOfWeek, state.preferences.language)}, ${IstClockUtils.formatDateWithMonthAndYear(istDate, state.preferences.language)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("dashboard_ist_date_text")
                                )
                                Text(
                                    text = "${DateUtils.formatDisplay(istDate)} • ${strings.istTimezoneLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = IstClockUtils.formatLiveTime(istNow),
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("dashboard_ist_time_text")
                            )
                        }
                    }
                }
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

        if (state.isLoading) {
            item {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_loading_indicator")
                )
            }
        }

        state.errorMessage?.let { err ->
            item {
                WarningBanner(
                    text = err,
                    modifier = Modifier.testTag("dashboard_error_banner")
                )
            }
        }

        if (!state.isLoading && deficit > 0.0) {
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

        // Prominent + Add Expected Payment CTA & Actual vs Projected Balances
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { showAddExpectedDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_add_expected_payment_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.addExpectedPaymentCta.removePrefix("+ ").trim(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = { onNavigate(ExpectedPaymentsRoute) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("dashboard_manage_expected_button")
                    ) {
                        Icon(Icons.Default.EventRepeat, contentDescription = strings.expectedPayments, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.expectedPayments, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(ExpectedPaymentsRoute) }
                        .testTag("dashboard_balances_card"),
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
                            Text(
                                text = strings.expectedPayments,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Manage →",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.currentActualBalanceLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    CurrencyUtils.formatRupees(expectedSummary.currentActualBalance),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("dashboard_actual_balance_value")
                                )
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text(strings.projectedFutureBalanceLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    CurrencyUtils.formatRupees(expectedSummary.projectedFutureBalance),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = if (expectedSummary.projectedFutureBalance >= 0.0) fin.income else fin.expense,
                                    modifier = Modifier.testTag("dashboard_projected_balance_value")
                                )
                            }
                        }
                        HorizontalDivider()
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.totalExpectedIncomeLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    CurrencyUtils.formatRupees(expectedSummary.totalExpectedIncome),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    color = fin.income
                                )
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(strings.totalExpectedExpensesLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    CurrencyUtils.formatRupees(expectedSummary.totalExpectedExpenses),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    color = fin.expense
                                )
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text(strings.expectedSavingsLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    CurrencyUtils.formatRupees(expectedSummary.expectedSavings),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    color = fin.savings
                                )
                            }
                        }
                    }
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

        // Separate Expected Income Section (Chronological)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.testTag("dashboard_expected_income_section")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.expectedIncomeTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = fin.income)
                        Text(
                            CurrencyUtils.formatRupees(expectedSummary.totalExpectedIncome),
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = fin.income
                        )
                    }
                    if (chronologicalExpectedIncome.isEmpty()) {
                        Text(
                            "No pending expected income. Tap + Add Expected Payment to schedule one.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        chronologicalExpectedIncome.take(4).forEach { ep ->
                            val status = DueDateTracker.evaluate(
                                targetDateIso = ep.expectedDateIso,
                                isPaidOrReceived = ep.status == ExpectedPaymentStatus.COMPLETED.name,
                                isPartial = ep.status == ExpectedPaymentStatus.PARTIAL.name,
                                todayIst = istDate
                            )
                            val rem = (ep.amount - ep.paidAmount).coerceAtLeast(0.0)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigate(ExpectedPaymentsRoute) }
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(ep.personOrName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(DateUtils.formatDisplay(ep.expectedDateIso), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        DueDateStatusPill(status = status, language = state.preferences.language, isIncome = true, useCompletedLabel = true)
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                AssistChip(
                                    onClick = { onMarkExpectedSettled(ep) },
                                    label = { Text(CurrencyUtils.formatRupees(rem), fontFamily = JetBrainsMonoFontFamily) },
                                    leadingIcon = { Icon(Icons.Default.Check, contentDescription = strings.markReceivedLabel, modifier = Modifier.size(16.dp)) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Separate Expected Expenses Section (Chronological)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.testTag("dashboard_expected_expense_section")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.expectedExpenseTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = fin.expense)
                        Text(
                            CurrencyUtils.formatRupees(expectedSummary.totalExpectedExpenses),
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = fin.expense
                        )
                    }
                    if (chronologicalExpectedExpenses.isEmpty()) {
                        Text(
                            "No pending expected expenses. Tap + Add Expected Payment to track one.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        chronologicalExpectedExpenses.take(4).forEach { ep ->
                            val status = DueDateTracker.evaluate(
                                targetDateIso = ep.expectedDateIso,
                                isPaidOrReceived = ep.status == ExpectedPaymentStatus.COMPLETED.name,
                                isPartial = ep.status == ExpectedPaymentStatus.PARTIAL.name,
                                todayIst = istDate
                            )
                            val rem = (ep.amount - ep.paidAmount).coerceAtLeast(0.0)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigate(ExpectedPaymentsRoute) }
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(ep.personOrName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(DateUtils.formatDisplay(ep.expectedDateIso), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        DueDateStatusPill(status = status, language = state.preferences.language, isIncome = false, useCompletedLabel = true)
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                AssistChip(
                                    onClick = { onMarkExpectedSettled(ep) },
                                    label = { Text(CurrencyUtils.formatRupees(rem), fontFamily = JetBrainsMonoFontFamily) },
                                    leadingIcon = { Icon(Icons.Default.Check, contentDescription = strings.markPaidLabel, modifier = Modifier.size(16.dp)) }
                                )
                            }
                        }
                    }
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

        // Upcoming Payments (Sorted by Nearest Due Date with IST Status Tracking)
        item {
            data class UpcomingDueItem(
                val title: String,
                val dateIso: String,
                val parsedDate: LocalDate?,
                val amount: Double,
                val isIncome: Boolean,
                val status: com.example.domain.model.DueDateStatus,
                val route: Any
            )

            val upcomingExpenses = state.expenseOccurrences
                .filter { it.status != "CANCELLED" && it.status != "PAID" }
                .map { occ ->
                    val status = DueDateTracker.evaluate(
                        targetDateIso = occ.dueDateIso,
                        isPaidOrReceived = occ.status == "PAID",
                        isCancelled = occ.status == "CANCELLED",
                        explicitOverdue = occ.status == "OVERDUE",
                        todayIst = istDate
                    )
                    UpcomingDueItem(
                        title = occ.title,
                        dateIso = occ.dueDateIso,
                        parsedDate = status.targetDate,
                        amount = (occ.amountDue - occ.amountPaid).coerceAtLeast(0.0),
                        isIncome = false,
                        status = status,
                        route = ExpenseRoute
                    )
                }

            val upcomingIncomes = state.incomeEntries
                .filter { it.status != "CANCELLED" && it.status != "RECEIVED" }
                .map { inc ->
                    val status = DueDateTracker.evaluate(
                        targetDateIso = inc.expectedDateIso,
                        isPaidOrReceived = inc.status == "RECEIVED",
                        isCancelled = inc.status == "CANCELLED",
                        explicitOverdue = false,
                        todayIst = istDate
                    )
                    UpcomingDueItem(
                        title = inc.sourceName,
                        dateIso = inc.expectedDateIso,
                        parsedDate = status.targetDate,
                        amount = if (inc.isOverride && inc.actualReceivedAmount != null) inc.actualReceivedAmount else inc.expectedAmount,
                        isIncome = true,
                        status = status,
                        route = IncomeRoute
                    )
                }

            val upcomingExpected = state.expectedPayments
                .filter { it.status != ExpectedPaymentStatus.COMPLETED.name }
                .map { ep ->
                    val isInc = ep.paymentType == ExpectedPaymentType.EXPECTED_INCOME.name
                    val status = DueDateTracker.evaluate(
                        targetDateIso = ep.expectedDateIso,
                        isPaidOrReceived = false,
                        isPartial = ep.status == ExpectedPaymentStatus.PARTIAL.name,
                        todayIst = istDate
                    )
                    UpcomingDueItem(
                        title = ep.personOrName,
                        dateIso = ep.expectedDateIso,
                        parsedDate = status.targetDate,
                        amount = (ep.amount - ep.paidAmount).coerceAtLeast(0.0),
                        isIncome = isInc,
                        status = status,
                        route = ExpectedPaymentsRoute
                    )
                }

            val upcoming = (upcomingExpenses + upcomingIncomes + upcomingExpected)
                .sortedWith(compareBy<UpcomingDueItem> { it.parsedDate ?: LocalDate.MAX }.thenBy { it.dateIso })
                .take(8)

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.testTag("dashboard_upcoming_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.upcomingPayments, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                strings.notifications,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.clickable { onNavigate(NotificationsRoute) }
                            )
                            Text(
                                "View All",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { onNavigate(ExpectedPaymentsRoute) }
                            )
                        }
                    }
                    if (upcoming.isEmpty()) {
                        Text("All payments settled for this month.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        upcoming.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigate(item.route) }
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "${item.title} (${if (item.isIncome) strings.income else strings.expenses})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = DateUtils.formatDisplay(item.dateIso),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        DueDateStatusPill(
                                            status = item.status,
                                            language = state.preferences.language,
                                            isIncome = item.isIncome
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    CurrencyUtils.formatRupees(item.amount),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = if (item.isIncome) fin.income else fin.expense
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddExpectedDialog) {
        ExpectedPaymentFormDialog(
            initialItem = null,
            language = state.preferences.language,
            existingExpectedPayments = state.expectedPayments,
            onSave = {
                onSaveExpectedPayment(it)
                showAddExpectedDialog = false
            },
            onDismiss = { showAddExpectedDialog = false }
        )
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
        HubEntry(strings.expectedPayments, "Expected income, expenses, partial & projected balance", Icons.Default.EventRepeat, MaterialTheme.colorScheme.primary, ExpectedPaymentsRoute),
        HubEntry(strings.personalProfile, state.preferences.fullName, Icons.Default.Person, MaterialTheme.colorScheme.primary, ProfileRoute),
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

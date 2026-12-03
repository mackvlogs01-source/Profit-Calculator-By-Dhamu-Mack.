package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.ExtraExpenseEntity
import com.example.domain.model.AppStrings
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.DateUtils
import com.example.domain.model.ExpenseCategories
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.MonthYearSelectorBar
import com.example.ui.components.MonthlyBarComparisonChart
import com.example.ui.components.WarningBanner
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.DashboardUiState

@Composable
fun SavingsManagerScreen(
    state: DashboardUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonth: (String) -> Unit,
    onToggleMonthLock: (String) -> Unit
) {
    val strings = AppStrings.get(state.preferences.language)
    val fin = LocalFinanceColors.current
    val snap = state.currentSnapshot
    val calc = state.liveSavingsBreakdown

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MonthYearSelectorBar(
                monthKey = state.selectedMonthKey,
                language = state.preferences.language,
                onPreviousMonth = onPreviousMonth,
                onNextMonth = onNextMonth,
                onSelectMonth = onSelectMonth
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = fin.savingsContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(strings.finalSavings, style = MaterialTheme.typography.titleMedium, color = fin.savings, fontWeight = FontWeight.Bold)
                            Text(
                                CurrencyUtils.formatRupees(snap?.finalSavings ?: (calc?.finalSavings ?: 0.0)),
                                style = MaterialTheme.typography.displaySmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = fin.savings
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(strings.cumulativeSavings, style = MaterialTheme.typography.labelMedium)
                            Text(
                                CurrencyUtils.formatRupees(state.cumulativeSavings),
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (snap?.isLocked == true) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = "Lock status"
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (snap?.isLocked == true) "Historical Report Locked (v${snap.appliedRuleVersion})" else "Open for Auto-Recalculation",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = snap?.isLocked ?: false,
                            onCheckedChange = { onToggleMonthLock(state.selectedMonthKey) }
                        )
                    }
                }
            }
        }

        val deficitAmt = snap?.deficitAmount ?: 0.0
        if (deficitAmt > 0.0) {
            item {
                WarningBanner("${strings.deficit}: ${CurrencyUtils.formatRupees(deficitAmt)}. Savings skipped to avoid negative balance.")
            }
        }

        // Step-by-step Rule Breakdown
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Savings Engine Audit (Rules 1–5)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    AuditRow("Total Income", snap?.expectedIncome ?: 0.0)
                    AuditRow("Total Expenses", -(snap?.totalExpenses ?: 0.0))
                    HorizontalDivider()
                    AuditRow("Rule 1 • Remaining Balance", snap?.remainingBalance ?: 0.0, bold = true)
                    AuditRow("Rule 2 & 3 • ${strings.basicSavings}", snap?.basicSavings ?: 0.0)
                    AuditRow("Rule 4 • ${strings.adjustmentTransfer}", snap?.adjustmentTransferToSavings ?: 0.0)
                    AuditRow("Rule 5 • ${strings.overflowTransfer}", snap?.overflowTransferToSavings ?: 0.0)
                    AuditRow("Manual Transfers from Extra", snap?.manualTransferToSavings ?: 0.0)
                    HorizontalDivider()
                    AuditRow(strings.finalSavings, snap?.finalSavings ?: 0.0, bold = true)
                    AuditRow(strings.extraBudgetAllocated, snap?.allocatedExtraBudget ?: 0.0)
                }
            }
        }

        if (calc != null && calc.appliedStepsLog.isNotEmpty()) {
            item {
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Calculation Execution Log", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        calc.appliedStepsLog.forEach { line ->
                            Text("• $line", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        if (state.allSnapshots.isNotEmpty()) {
            item {
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Monthly Savings Trajectory", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        MonthlyBarComparisonChart(
                            labels = state.allSnapshots.takeLast(6).map { it.monthKey },
                            incomeValues = state.allSnapshots.takeLast(6).map { it.expectedIncome },
                            expenseValues = state.allSnapshots.takeLast(6).map { it.totalExpenses },
                            savingsValues = state.allSnapshots.takeLast(6).map { it.finalSavings }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditRow(label: String, amount: Double, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(
            CurrencyUtils.formatRupees(amount),
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
fun ExtraExpenseManagerScreen(
    state: DashboardUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonth: (String) -> Unit,
    onAddExtraExpense: (String, Double, String, String, String) -> Unit,
    onDeleteExtraExpense: (ExtraExpenseEntity) -> Unit,
    onTransferUnusedToSavings: (Double) -> Unit,
    onCarryForwardUnused: (Double) -> Unit
) {
    val strings = AppStrings.get(state.preferences.language)
    val fin = LocalFinanceColors.current
    val snap = state.currentSnapshot

    val allocated = snap?.allocatedExtraBudget ?: (state.liveSavingsBreakdown?.allocatedExtraBudget ?: 0.0)
    val protectedReserve = snap?.protectedReserve ?: (state.liveSavingsBreakdown?.protectedReserve ?: 0.0)
    val freelySpendable = snap?.freelySpendableBudget ?: (state.liveSavingsBreakdown?.freelySpendableBudget ?: 0.0)
    val actualSpent = state.extraExpenses.sumOf { it.amount }
    val remainingSpendable = (freelySpendable - actualSpent).coerceAtLeast(0.0)
    val unusedAboveReserve = (allocated - protectedReserve - actualSpent).coerceAtLeast(0.0)
    val insufficientFunds = (snap?.deficitAmount ?: 0.0) > 0.0 || allocated < state.activeRuleSet.protectedReserve || actualSpent > freelySpendable

    var showAddDialog by remember { mutableStateOf(false) }
    var deleteConfirm by remember { mutableStateOf<ExtraExpenseEntity?>(null) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.testTag("add_extra_expense_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Record Extra Expense")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                MonthYearSelectorBar(
                    monthKey = state.selectedMonthKey,
                    language = state.preferences.language,
                    onPreviousMonth = onPreviousMonth,
                    onNextMonth = onNextMonth,
                    onSelectMonth = onSelectMonth
                )
            }

            if (insufficientFunds) {
                item {
                    WarningBanner(strings.insufficientFundsWarning)
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = fin.extraContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(strings.extraExpenses, style = MaterialTheme.typography.titleLarge, color = fin.extra, fontWeight = FontWeight.Bold)
                        AuditRow(strings.extraBudgetAllocated, allocated, bold = true)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Shield, contentDescription = "Protected Reserve", tint = fin.extra)
                            Spacer(Modifier.width(6.dp))
                            Text("${strings.protectedReserve}: ${CurrencyUtils.formatRupees(protectedReserve)} (Never transferred to savings)", style = MaterialTheme.typography.bodySmall)
                        }
                        AuditRow(strings.freelySpendable, freelySpendable)
                        AuditRow(strings.actualExtraSpent, actualSpent)
                        AuditRow(strings.remainingSpendable, remainingSpendable, bold = true)

                        val ratio = if (freelySpendable > 0.0) (actualSpent / freelySpendable).toFloat().coerceIn(0f, 1f) else 0f
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = fin.extra
                        )

                        if (unusedAboveReserve > 0.0) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onTransferUnusedToSavings(unusedAboveReserve) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Move ₹${unusedAboveReserve.toInt()} to Savings")
                                }
                                OutlinedButton(
                                    onClick = { onCarryForwardUnused(unusedAboveReserve) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Carry Forward")
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("Recorded Actual Extra Expenses (${state.extraExpenses.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (state.extraExpenses.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Text(
                            "No actual extra expenses recorded yet. Allocated budget is NOT assumed spent automatically.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(state.extraExpenses, key = { it.id }) { item ->
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("${DateUtils.formatDisplay(item.dateIso)} • ${item.category}", style = MaterialTheme.typography.bodySmall)
                                if (item.notes.isNotBlank()) Text(item.notes, style = MaterialTheme.typography.bodySmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    CurrencyUtils.formatRupees(item.amount),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = fin.extra,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(onClick = { deleteConfirm = item }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Personal") }
        var dateTxt by remember { mutableStateOf(DateUtils.formatDisplay(DateUtils.financialPeriodForMonth(state.selectedMonthKey).first)) }
        var notes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Record Extra Expense") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Description") })
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") })
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ExpenseCategories.DEFAULT_CATEGORIES) { cat ->
                            FilterChip(
                                selected = category.equals(cat, ignoreCase = true),
                                onClick = { category = cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                    OutlinedTextField(value = dateTxt, onValueChange = { dateTxt = it }, label = { Text("Date (DD-MM-YYYY)") })
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amount.toDoubleOrNull() ?: 0.0
                    if (title.isNotBlank() && amt > 0.0) {
                        val dateIso = DateUtils.parseDisplayOrIso(dateTxt)?.let { DateUtils.toIso(it) }
                            ?: DateUtils.toIso(DateUtils.financialPeriodForMonth(state.selectedMonthKey).first)
                        onAddExtraExpense(title.trim(), amt, dateIso, category.ifBlank { "Personal" }, notes)
                        showAddDialog = false
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text(strings.cancel) } }
        )
    }

    deleteConfirm?.let { item ->
        DeleteConfirmDialog(
            title = strings.confirmDeleteTitle,
            message = "${strings.confirmDeleteMessage}\n(${item.title})",
            onConfirm = {
                onDeleteExtraExpense(item)
                deleteConfirm = null
            },
            onDismiss = { deleteConfirm = null }
        )
    }
}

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ExpectedPaymentEntity
import com.example.domain.model.AppStrings
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.DateUtils
import com.example.domain.model.ExpectedPaymentStatus
import com.example.domain.model.ExpectedPaymentType
import com.example.domain.model.IstClockUtils
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.ExpectedDatePickerDialog
import com.example.ui.components.ExpectedPartialPaymentDialog
import com.example.ui.components.ExpectedPaymentFormDialog
import com.example.ui.components.ExpectedPaymentItemCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.DashboardUiState
import java.time.LocalDate

@Composable
fun ExpectedPaymentsScreen(
    state: DashboardUiState,
    todayIst: LocalDate = IstClockUtils.todayIst(),
    onSaveExpectedPayment: (ExpectedPaymentEntity) -> Unit,
    onDeleteExpectedPayment: (ExpectedPaymentEntity) -> Unit,
    onRescheduleExpectedPayment: (ExpectedPaymentEntity, String) -> Unit,
    onMarkSettled: (ExpectedPaymentEntity) -> Unit,
    onRecordPartial: (ExpectedPaymentEntity, Double) -> Unit
) {
    val language = state.preferences.language
    val strings = AppStrings.get(language)
    val fin = LocalFinanceColors.current
    val summary = state.expectedSummary

    var filterTab by remember { mutableStateOf("ALL") } // ALL, INCOME, EXPENSE, PENDING, COMPLETED
    var showFormFor by remember { mutableStateOf<Pair<Boolean, ExpectedPaymentEntity?>?>(null) }
    var partialTarget by remember { mutableStateOf<ExpectedPaymentEntity?>(null) }
    var rescheduleTarget by remember { mutableStateOf<ExpectedPaymentEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<ExpectedPaymentEntity?>(null) }

    val sortedItems = remember(state.expectedPayments, filterTab) {
        val filtered = when (filterTab) {
            "INCOME" -> state.expectedPayments.filter { it.paymentType == ExpectedPaymentType.EXPECTED_INCOME.name }
            "EXPENSE" -> state.expectedPayments.filter { it.paymentType == ExpectedPaymentType.EXPECTED_EXPENSE.name }
            "PENDING" -> state.expectedPayments.filter { it.status != ExpectedPaymentStatus.COMPLETED.name }
            "COMPLETED" -> state.expectedPayments.filter { it.status == ExpectedPaymentStatus.COMPLETED.name }
            else -> state.expectedPayments
        }
        filtered.sortedWith(
            compareBy<ExpectedPaymentEntity> { it.status == ExpectedPaymentStatus.COMPLETED.name }
                .thenBy { DateUtils.parseDisplayOrIso(it.expectedDateIso) ?: LocalDate.MAX }
                .thenBy { it.expectedDateIso }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("expected_payments_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = { showFormFor = true to null },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_expected_payment_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.addExpectedPaymentCta.removePrefix("+ ").trim(), fontWeight = FontWeight.Bold)
            }
        }

        // Automatic Financial Summary Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.testTag("expected_summary_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        strings.expectedPayments,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.totalExpectedIncomeLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                CurrencyUtils.formatRupees(summary.totalExpectedIncome),
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = fin.income
                            )
                        }
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text(strings.totalExpectedExpensesLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                CurrencyUtils.formatRupees(summary.totalExpectedExpenses),
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = fin.expense
                            )
                        }
                    }
                    HorizontalDivider()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.currentActualBalanceLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                CurrencyUtils.formatRupees(summary.currentActualBalance),
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text(strings.projectedFutureBalanceLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                CurrencyUtils.formatRupees(summary.projectedFutureBalance),
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = if (summary.projectedFutureBalance >= 0.0) fin.income else fin.expense
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(strings.expectedSavingsLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            CurrencyUtils.formatRupees(summary.expectedSavings),
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = fin.savings
                        )
                    }
                }
            }
        }

        // Filter tabs
        item {
            val tabs = listOf(
                "ALL" to "All (${state.expectedPayments.size})",
                "INCOME" to strings.expectedIncomeTitle,
                "EXPENSE" to strings.expectedExpenseTitle,
                "PENDING" to strings.pending,
                "COMPLETED" to strings.completedLabel
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tabs) { (key, label) ->
                    FilterChip(
                        selected = filterTab == key,
                        onClick = { filterTab = key },
                        label = { Text(label) },
                        modifier = Modifier.testTag("ep_filter_$key")
                    )
                }
            }
        }

        if (sortedItems.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "No expected payments in this view.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(sortedItems, key = { "ep_${it.id}" }) { item ->
                ExpectedPaymentItemCard(
                    item = item,
                    language = language,
                    todayIst = todayIst,
                    onMarkSettled = { onMarkSettled(item) },
                    onOpenPartial = { partialTarget = item },
                    onReschedule = { rescheduleTarget = item },
                    onEdit = { showFormFor = true to item },
                    onDelete = { deleteTarget = item }
                )
            }
        }
    }

    showFormFor?.let { (_, editingItem) ->
        ExpectedPaymentFormDialog(
            initialItem = editingItem,
            language = language,
            existingExpectedPayments = state.expectedPayments,
            onSave = {
                onSaveExpectedPayment(it)
                showFormFor = null
            },
            onDismiss = { showFormFor = null }
        )
    }

    partialTarget?.let { target ->
        ExpectedPartialPaymentDialog(
            item = target,
            language = language,
            onConfirmPartial = { amt ->
                onRecordPartial(target, amt)
                partialTarget = null
            },
            onDismiss = { partialTarget = null }
        )
    }

    rescheduleTarget?.let { target ->
        ExpectedDatePickerDialog(
            initialDateIso = target.expectedDateIso,
            onDatePickedIso = { newIso ->
                onRescheduleExpectedPayment(target, newIso)
                rescheduleTarget = null
            },
            onDismiss = { rescheduleTarget = null }
        )
    }

    deleteTarget?.let { target ->
        DeleteConfirmDialog(
            title = strings.confirmDeleteTitle,
            message = "${strings.confirmDeleteMessage}\n(${target.personOrName} – ${CurrencyUtils.formatRupees(target.amount)})",
            onConfirm = {
                onDeleteExpectedPayment(target)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

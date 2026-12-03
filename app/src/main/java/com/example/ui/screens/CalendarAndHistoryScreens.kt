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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.ExpenseOccurrenceEntity
import com.example.data.local.ExtraExpenseEntity
import com.example.data.local.IncomeEntryEntity
import com.example.domain.model.AppStrings
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.DateUtils
import com.example.ui.components.MonthYearSelectorBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.DashboardUiState
import java.time.LocalDate

@Composable
fun MonthlyCalendarScreen(
    state: DashboardUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonth: (String) -> Unit
) {
    val strings = AppStrings.get(state.preferences.language)
    val fin = LocalFinanceColors.current
    val ym = DateUtils.parseMonthKey(state.selectedMonthKey)
    val daysInMonth = ym.lengthOfMonth()
    val firstDayOffset = (ym.atDay(1).dayOfWeek.value - 1) // Monday = 0
    var selectedDateIso by remember(state.selectedMonthKey) {
        mutableStateOf(DateUtils.toIso(DateUtils.financialPeriodForMonth(state.selectedMonthKey).first))
    }

    val incomeByDate = state.incomeEntries.groupBy { it.expectedDateIso }
    val expenseByDate = state.expenseOccurrences.groupBy { it.dueDateIso }
    val extraByDate = state.extraExpenses.groupBy { it.dateIso }
    val cancelByDate = state.cancelledLogs.groupBy { it.dateIso }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(strings.calendar, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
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
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                            Text(
                                d,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    val totalCells = firstDayOffset + daysInMonth
                    val rows = (totalCells + 6) / 7
                    for (r in 0 until rows) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (c in 0 until 7) {
                                val cellIndex = r * 7 + c
                                val dayNum = cellIndex - firstDayOffset + 1
                                if (dayNum in 1..daysInMonth) {
                                    val dateIso = DateUtils.toIso(ym.atDay(dayNum))
                                    val isSelected = dateIso == selectedDateIso
                                    val hasInc = incomeByDate.containsKey(dateIso)
                                    val hasExp = expenseByDate.containsKey(dateIso)
                                    val hasExt = extraByDate.containsKey(dateIso)

                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { selectedDateIso = dateIso },
                                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                dayNum.toString(),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                if (hasInc) Dot(fin.income)
                                                if (hasExp) Dot(fin.expense)
                                                if (hasExt) Dot(fin.extra)
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f).height(48.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                "Events on ${DateUtils.formatDisplay(selectedDateIso)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        val dayIncomes = incomeByDate[selectedDateIso].orEmpty()
        val dayExpenses = expenseByDate[selectedDateIso].orEmpty()
        val dayExtras = extraByDate[selectedDateIso].orEmpty()
        val dayCancels = cancelByDate[selectedDateIso].orEmpty()

        if (dayIncomes.isEmpty() && dayExpenses.isEmpty() && dayExtras.isEmpty() && dayCancels.isEmpty()) {
            item {
                Text("No scheduled transactions on this date.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(dayIncomes, key = { "cal_inc_${it.id}" }) { inc ->
                CalendarEventCard("Income: ${inc.sourceName}", inc.expectedAmount, inc.status, fin.income)
            }
            items(dayExpenses, key = { "cal_exp_${it.id}" }) { exp ->
                CalendarEventCard("Expense: ${exp.title}", exp.amountDue, exp.status, fin.expense)
            }
            items(dayExtras, key = { "cal_ext_${it.id}" }) { ext ->
                CalendarEventCard("Extra: ${ext.title}", ext.amount, ext.category, fin.extra)
            }
            items(dayCancels, key = { "cal_can_${it.id}" }) { c ->
                CalendarEventCard("Cancelled Tiffins (${c.cancelledCount})", 0.0, c.note, MaterialTheme.colorScheme.secondary)
            }
        }
    }
}

@Composable
private fun Dot(color: Color) {
    Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(color))
}

@Composable
private fun CalendarEventCard(title: String, amount: Double, status: String, color: Color) {
    Card(shape = RoundedCornerShape(14.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (amount > 0.0) {
                Text(CurrencyUtils.formatRupees(amount), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = color)
            }
        }
    }
}

data class UnifiedLedgerItem(
    val id: String,
    val type: String, // INCOME, EXPENSE, EXTRA
    val title: String,
    val dateIso: String,
    val monthKey: String,
    val status: String,
    val amount: Double,
    val notes: String
)

@Composable
fun TransactionHistoryScreen(
    language: AppLanguageStateWrapper,
    allIncomes: List<IncomeEntryEntity>,
    allExpenses: List<ExpenseOccurrenceEntity>,
    allExtras: List<ExtraExpenseEntity>
) {
    val strings = AppStrings.get(language.language)
    val fin = LocalFinanceColors.current
    var query by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("ALL") }
    var statusFilter by remember { mutableStateOf("ALL") }

    val unified = remember(allIncomes, allExpenses, allExtras) {
        val list = mutableListOf<UnifiedLedgerItem>()
        allIncomes.forEach {
            list.add(UnifiedLedgerItem("inc_${it.id}", "INCOME", it.sourceName, it.expectedDateIso, it.monthKey, it.status, it.expectedAmount, it.notes))
        }
        allExpenses.forEach {
            list.add(UnifiedLedgerItem("exp_${it.id}", "EXPENSE", it.title, it.dueDateIso, it.monthKey, it.status, it.amountDue, it.notes))
        }
        allExtras.forEach {
            list.add(UnifiedLedgerItem("ext_${it.id}", "EXTRA", it.title, it.dateIso, it.monthKey, "RECORDED", it.amount, it.notes))
        }
        list.sortedByDescending { it.dateIso }
    }

    val filtered = remember(unified, query, typeFilter, statusFilter) {
        unified.filter { item ->
            val matchesQuery = query.isBlank() || item.title.contains(query, ignoreCase = true) ||
                item.notes.contains(query, ignoreCase = true) || DateUtils.formatDisplay(item.dateIso).contains(query)
            val matchesType = typeFilter == "ALL" || item.type == typeFilter
            val matchesStatus = statusFilter == "ALL" || item.status == statusFilter
            matchesQuery && matchesType && matchesStatus
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(strings.history, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search name, note, or DD-MM-YYYY") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("history_search_input")
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("ALL", "INCOME", "EXPENSE", "EXTRA")) { t ->
                    FilterChip(selected = typeFilter == t, onClick = { typeFilter = t }, label = { Text(t) })
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("ALL", "PENDING", "PAID", "OVERDUE", "EXPECTED", "RECEIVED")) { st ->
                    FilterChip(selected = statusFilter == st, onClick = { statusFilter = st }, label = { Text(st) })
                }
            }
        }
        item {
            Text("Showing ${filtered.size} transaction(s)", style = MaterialTheme.typography.labelLarge)
        }
        items(filtered, key = { it.id }) { item ->
            val color = when (item.type) {
                "INCOME" -> fin.income
                "EXPENSE" -> fin.expense
                else -> fin.extra
            }
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "${DateUtils.formatDisplay(item.dateIso)} (${item.monthKey}) • ${item.type} • ${item.status}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (item.notes.isNotBlank()) Text(item.notes, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        CurrencyUtils.formatRupees(item.amount),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = color
                    )
                }
            }
        }
    }
}

data class AppLanguageStateWrapper(val language: com.example.domain.model.AppLanguage)

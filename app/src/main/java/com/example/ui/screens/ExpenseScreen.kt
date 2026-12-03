package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forward
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import com.example.data.local.ExpenseDefinitionEntity
import com.example.data.local.ExpenseOccurrenceEntity
import com.example.domain.model.AppStrings
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.DateUtils
import com.example.domain.model.DueDateTracker
import com.example.domain.model.ExpenseCategories
import com.example.domain.model.ExpenseFrequency
import com.example.domain.model.ExpenseStatus
import com.example.domain.model.ExpenseType
import com.example.domain.model.IstClockUtils
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.DueDateStatusPill
import com.example.ui.components.MonthYearSelectorBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.DashboardUiState
import java.time.LocalDate

@Composable
fun ExpenseManagerScreen(
    state: DashboardUiState,
    todayIst: LocalDate = IstClockUtils.todayIst(),
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonth: (String) -> Unit,
    onSaveDefinition: (ExpenseDefinitionEntity) -> Unit,
    onTogglePauseDefinition: (ExpenseDefinitionEntity) -> Unit,
    onDeleteDefinition: (Long) -> Unit,
    onUpdateOccurrence: (ExpenseOccurrenceEntity) -> Unit,
    onMarkExpensePaid: (ExpenseOccurrenceEntity, Double, ExpenseStatus, String) -> Unit,
    onDeleteOccurrence: (ExpenseOccurrenceEntity) -> Unit,
    onCarryForwardUnpaid: () -> Unit
) {
    val strings = AppStrings.get(state.preferences.language)
    val fin = LocalFinanceColors.current
    var filterTab by remember { mutableStateOf("ALL") } // ALL, ONE_TIME, RECURRING, UNPAID, RULES
    var editingDef by remember { mutableStateOf<ExpenseDefinitionEntity?>(null) }
    var editingOcc by remember { mutableStateOf<ExpenseOccurrenceEntity?>(null) }
    var partialOcc by remember { mutableStateOf<ExpenseOccurrenceEntity?>(null) }
    var deleteDefConfirm by remember { mutableStateOf<ExpenseDefinitionEntity?>(null) }
    var deleteOccConfirm by remember { mutableStateOf<ExpenseOccurrenceEntity?>(null) }

    val activeOccs = state.expenseOccurrences
    val totalDue = activeOccs.filter { it.status != ExpenseStatus.CANCELLED.name }.sumOf { it.amountDue }
    val totalPaid = activeOccs.sumOf { it.amountPaid }
    val totalPending = (totalDue - totalPaid).coerceAtLeast(0.0)

    val filteredOccs = remember(activeOccs, filterTab) {
        val base = when (filterTab) {
            "ONE_TIME" -> activeOccs.filter { it.expenseType == ExpenseType.ONE_TIME.name }
            "RECURRING" -> activeOccs.filter { it.expenseType == ExpenseType.RECURRING.name }
            "UNPAID" -> activeOccs.filter { it.status in listOf("PENDING", "PARTIAL", "OVERDUE") }
            else -> activeOccs
        }
        base.sortedWith(
            compareBy<ExpenseOccurrenceEntity> {
                it.status == ExpenseStatus.PAID.name || it.status == ExpenseStatus.CANCELLED.name
            }.thenBy { DateUtils.parseDisplayOrIso(it.dueDateIso) ?: LocalDate.MAX }
                .thenBy { it.dueDateIso }
        )
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingDef = ExpenseDefinitionEntity(
                        name = "",
                        amount = 0.0,
                        category = "General",
                        expenseType = ExpenseType.ONE_TIME.name,
                        frequency = ExpenseFrequency.ONCE.name,
                        startDateIso = DateUtils.toIso(DateUtils.financialPeriodForMonth(state.selectedMonthKey).first)
                    )
                },
                modifier = Modifier.testTag("add_expense_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Expense")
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

            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = fin.expenseContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(strings.expenses, style = MaterialTheme.typography.titleLarge, color = fin.expense, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Total Scheduled", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    CurrencyUtils.formatRupees(totalDue),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = fin.expense
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${strings.paid}: ${CurrencyUtils.formatRupees(totalPaid)}", style = MaterialTheme.typography.bodySmall)
                                Text("${strings.pending}: ${CurrencyUtils.formatRupees(totalPending)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (totalPending > 0.0) {
                            OutlinedButton(
                                onClick = onCarryForwardUnpaid,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Forward, contentDescription = "Carry Forward")
                                Spacer(Modifier.width(8.dp))
                                Text("Carry Forward Unpaid to Next Month")
                            }
                        }
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val tabs = listOf(
                        "ALL" to "All (${activeOccs.size})",
                        "ONE_TIME" to "Type A: One-Time",
                        "RECURRING" to "Type B: Recurring",
                        "UNPAID" to "Unpaid",
                        "RULES" to "Templates (${state.expenseDefinitions.size})"
                    )
                    items(tabs) { (key, label) ->
                        FilterChip(
                            selected = filterTab == key,
                            onClick = { filterTab = key },
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (filterTab == "RULES") {
                items(state.expenseDefinitions, key = { "def_${it.id}" }) { def ->
                    Card(shape = RoundedCornerShape(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(def.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${def.expenseType} • ${def.frequency} • ${CurrencyUtils.formatRupees(def.amount)}" +
                                        if (def.isPaused) " • ${strings.paused}" else " • ${strings.active}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "From ${DateUtils.formatDisplay(def.startDateIso)}" +
                                        (def.endDateIso?.let { " to ${DateUtils.formatDisplay(it)}" } ?: ""),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Row {
                                IconButton(onClick = { onTogglePauseDefinition(def) }) {
                                    Icon(
                                        if (def.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                        contentDescription = if (def.isPaused) "Resume" else "Pause"
                                    )
                                }
                                IconButton(onClick = { editingDef = def }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit")
                                }
                                IconButton(onClick = { deleteDefConfirm = def }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            } else {
                items(filteredOccs, key = { "occ_${it.id}" }) { occ ->
                    val dueStatus = DueDateTracker.evaluate(
                        targetDateIso = occ.dueDateIso,
                        isPaidOrReceived = occ.status == ExpenseStatus.PAID.name,
                        isCancelled = occ.status == ExpenseStatus.CANCELLED.name,
                        explicitOverdue = occ.status == ExpenseStatus.OVERDUE.name,
                        todayIst = todayIst
                    )
                    Card(shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(occ.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Due: ${DateUtils.formatDisplay(occ.dueDateIso)} • ${occ.expenseType} • ${occ.status}" +
                                            if (occ.isCarriedForward) " (Carried from ${occ.originalMonthKey})" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    DueDateStatusPill(
                                        status = dueStatus,
                                        language = state.preferences.language,
                                        isIncome = false
                                    )
                                    if (occ.notes.isNotBlank()) {
                                        Text(occ.notes, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        CurrencyUtils.formatRupees(occ.amountDue),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = fin.expense
                                    )
                                    if (occ.amountPaid > 0.0) {
                                        Text(
                                            "Paid: ${CurrencyUtils.formatRupees(occ.amountPaid)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = fin.income
                                        )
                                    }
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (occ.status != ExpenseStatus.PAID.name) {
                                    item {
                                        AssistChip(
                                            onClick = { onMarkExpensePaid(occ, occ.amountDue, ExpenseStatus.PAID, occ.notes) },
                                            label = { Text(strings.paid) },
                                            leadingIcon = { Icon(Icons.Default.Check, contentDescription = "Pay") }
                                        )
                                    }
                                    item {
                                        AssistChip(
                                            onClick = { partialOcc = occ },
                                            label = { Text(strings.partial) }
                                        )
                                    }
                                }
                                item {
                                    AssistChip(
                                        onClick = { editingOcc = occ },
                                        label = { Text("Edit Date/Status") },
                                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = "Edit") }
                                    )
                                }
                                item {
                                    IconButton(onClick = { deleteOccConfirm = occ }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add/Edit Expense Definition Dialog
    editingDef?.let { def ->
        var name by remember { mutableStateOf(def.name) }
        var amount by remember { mutableStateOf(if (def.amount == 0.0) "" else def.amount.toString()) }
        var category by remember { mutableStateOf(def.category) }
        var type by remember { mutableStateOf(ExpenseType.entries.firstOrNull { it.name == def.expenseType } ?: ExpenseType.ONE_TIME) }
        var freq by remember { mutableStateOf(ExpenseFrequency.entries.firstOrNull { it.name == def.frequency } ?: ExpenseFrequency.ONCE) }
        var intervalDays by remember { mutableStateOf(def.intervalDays.toString()) }
        var dayOfMonth by remember { mutableStateOf(def.dayOfMonth.toString()) }
        var startDateTxt by remember { mutableStateOf(DateUtils.formatDisplay(def.startDateIso)) }
        var endDateTxt by remember { mutableStateOf(def.endDateIso?.let { DateUtils.formatDisplay(it) } ?: "") }
        var notes by remember { mutableStateOf(def.notes) }

        AlertDialog(
            onDismissRequest = { editingDef = null },
            title = { Text(if (def.id == 0L) "Add Expense" else "Edit Expense") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") })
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExpenseType.entries.forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = {
                                    type = t
                                    freq = if (t == ExpenseType.ONE_TIME) ExpenseFrequency.ONCE else ExpenseFrequency.MONTHLY_ON_DAY
                                },
                                label = { Text(if (t == ExpenseType.ONE_TIME) "Type A: One-Time" else "Type B: Recurring") }
                            )
                        }
                    }
                    if (type == ExpenseType.RECURRING) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(ExpenseFrequency.entries.filter { it != ExpenseFrequency.ONCE }) { f ->
                                FilterChip(selected = freq == f, onClick = { freq = f }, label = { Text(f.name) })
                            }
                        }
                        if (freq == ExpenseFrequency.EVERY_N_DAYS || freq == ExpenseFrequency.CUSTOM_INTERVAL) {
                            OutlinedTextField(
                                value = intervalDays,
                                onValueChange = { intervalDays = it.filter(Char::isDigit) },
                                label = { Text("Interval (Days)") }
                            )
                        }
                        if (freq == ExpenseFrequency.MONTHLY_ON_DAY) {
                            OutlinedTextField(
                                value = dayOfMonth,
                                onValueChange = { dayOfMonth = it.filter(Char::isDigit) },
                                label = { Text("Day of Month (1–31)") }
                            )
                        }
                    }
                    OutlinedTextField(value = startDateTxt, onValueChange = { startDateTxt = it }, label = { Text("Start / Due Date (DD-MM-YYYY)") })
                    if (type == ExpenseType.RECURRING) {
                        OutlinedTextField(value = endDateTxt, onValueChange = { endDateTxt = it }, label = { Text("End Date (optional DD-MM-YYYY)") })
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") })
                    val isBlockedRecurringCanteen = type == ExpenseType.RECURRING && ExpenseCategories.isBlockedCanteen(name, category)
                    if (isBlockedRecurringCanteen) {
                        Text(
                            text = "Canteen is removed from recurring expenses and future budgets.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                val amtPreview = amount.toDoubleOrNull() ?: 0.0
                val isBlockedRecurringCanteen = type == ExpenseType.RECURRING && ExpenseCategories.isBlockedCanteen(name, category)
                Button(
                    onClick = {
                        val amt = amount.toDoubleOrNull() ?: 0.0
                        if (name.isNotBlank() && amt > 0.0 && !isBlockedRecurringCanteen) {
                            val sIso = DateUtils.parseDisplayOrIso(startDateTxt)?.let { DateUtils.toIso(it) } ?: def.startDateIso
                            val eIso = endDateTxt.takeIf { it.isNotBlank() }?.let { DateUtils.parseDisplayOrIso(it)?.let { d -> DateUtils.toIso(d) } }
                            onSaveDefinition(
                                def.copy(
                                    name = name.trim(),
                                    amount = amt,
                                    category = category.ifBlank { "General" },
                                    expenseType = type.name,
                                    frequency = if (type == ExpenseType.ONE_TIME) ExpenseFrequency.ONCE.name else freq.name,
                                    intervalDays = intervalDays.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                                    dayOfMonth = dayOfMonth.toIntOrNull()?.coerceIn(1, 31) ?: 15,
                                    startDateIso = sIso,
                                    endDateIso = eIso,
                                    notes = notes
                                )
                            )
                            editingDef = null
                        }
                    },
                    enabled = name.isNotBlank() && amtPreview > 0.0 && !isBlockedRecurringCanteen
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { editingDef = null }) { Text(strings.cancel) } }
        )
    }

    // Partial Payment Dialog
    partialOcc?.let { occ ->
        var paidTxt by remember { mutableStateOf(occ.amountPaid.toString()) }
        var noteTxt by remember { mutableStateOf(occ.notes) }
        AlertDialog(
            onDismissRequest = { partialOcc = null },
            title = { Text("Partial Payment – ${occ.title}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Total Due: ${CurrencyUtils.formatRupees(occ.amountDue)}")
                    OutlinedTextField(
                        value = paidTxt,
                        onValueChange = { paidTxt = it },
                        label = { Text("Amount Paid (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = noteTxt, onValueChange = { noteTxt = it }, label = { Text("Notes") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = paidTxt.toDoubleOrNull() ?: 0.0
                    val st = if (amt >= occ.amountDue) ExpenseStatus.PAID else ExpenseStatus.PARTIAL
                    onMarkExpensePaid(occ, amt, st, noteTxt)
                    partialOcc = null
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { partialOcc = null }) { Text(strings.cancel) } }
        )
    }

    // Edit Occurrence Date / Status / Notes (preserves transaction history!)
    editingOcc?.let { occ ->
        var dueDateTxt by remember { mutableStateOf(DateUtils.formatDisplay(occ.dueDateIso)) }
        var status by remember { mutableStateOf(ExpenseStatus.entries.firstOrNull { it.name == occ.status } ?: ExpenseStatus.PENDING) }
        var notes by remember { mutableStateOf(occ.notes) }

        AlertDialog(
            onDismissRequest = { editingOcc = null },
            title = { Text("Edit Transaction – ${occ.title}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = dueDateTxt, onValueChange = { dueDateTxt = it }, label = { Text("Due Date (DD-MM-YYYY)") })
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ExpenseStatus.entries) { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.name) })
                        }
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = DateUtils.parseDisplayOrIso(dueDateTxt)
                    val newIso = parsed?.let { DateUtils.toIso(it) } ?: occ.dueDateIso
                    val paid = when (status) {
                        ExpenseStatus.PAID -> occ.amountDue
                        ExpenseStatus.CANCELLED, ExpenseStatus.PENDING, ExpenseStatus.OVERDUE -> 0.0
                        ExpenseStatus.PARTIAL -> occ.amountPaid
                    }
                    onUpdateOccurrence(
                        occ.copy(
                            dueDateIso = newIso,
                            status = status.name,
                            amountPaid = paid,
                            paidDateIso = if (status == ExpenseStatus.PAID) DateUtils.toIso(LocalDate.now()) else occ.paidDateIso,
                            notes = notes
                        )
                    )
                    editingOcc = null
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { editingOcc = null }) { Text(strings.cancel) } }
        )
    }

    deleteDefConfirm?.let { def ->
        DeleteConfirmDialog(
            title = strings.confirmDeleteTitle,
            message = "${strings.confirmDeleteMessage}\n(${def.name})",
            onConfirm = {
                onDeleteDefinition(def.id)
                deleteDefConfirm = null
            },
            onDismiss = { deleteDefConfirm = null }
        )
    }

    deleteOccConfirm?.let { occ ->
        DeleteConfirmDialog(
            title = strings.confirmDeleteTitle,
            message = "${strings.confirmDeleteMessage}\n(${occ.title} – ${DateUtils.formatDisplay(occ.dueDateIso)})",
            onConfirm = {
                onDeleteOccurrence(occ)
                deleteOccConfirm = null
            },
            onDismiss = { deleteOccConfirm = null }
        )
    }
}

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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import com.example.data.local.CancelledTiffinLogEntity
import com.example.data.local.IncomeEntryEntity
import com.example.data.local.IncomeSourceEntity
import com.example.domain.model.AppStrings
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.DateUtils
import com.example.domain.model.DueDateTracker
import com.example.domain.model.IncomeFrequency
import com.example.domain.model.IstClockUtils
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.DueDateStatusPill
import com.example.ui.components.MonthYearSelectorBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.DashboardUiState
import java.time.LocalDate

@Composable
fun IncomeManagerScreen(
    state: DashboardUiState,
    todayIst: LocalDate = IstClockUtils.todayIst(),
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonth: (String) -> Unit,
    onUpdateCancelledCount: (Int) -> Unit,
    onAddCancelledDateLog: (Long, String, Int, String) -> Unit,
    onDeleteCancelledDateLog: (CancelledTiffinLogEntity) -> Unit,
    onSaveSource: (IncomeSourceEntity) -> Unit,
    onDeleteSource: (Long) -> Unit,
    onSaveEntry: (IncomeEntryEntity) -> Unit,
    onDeleteEntry: (IncomeEntryEntity) -> Unit
) {
    val strings = AppStrings.get(state.preferences.language)
    val fin = LocalFinanceColors.current
    val rule = state.activeRuleSet
    val totalExpected = state.incomeEntries.filter { it.status != "CANCELLED" }.sumOf {
        if (it.isOverride && it.actualReceivedAmount != null) it.actualReceivedAmount else it.expectedAmount
    }
    val totalReceived = state.incomeEntries.sumOf { it.actualReceivedAmount ?: 0.0 }
    val currentCancelled = state.incomeEntries.sumOf { it.cancelledTiffins }

    var editingEntry by remember { mutableStateOf<IncomeEntryEntity?>(null) }
    var showAddEntryDialog by remember { mutableStateOf(false) }
    var showSourceDialog by remember { mutableStateOf<IncomeSourceEntity?>(null) }
    var showAddCancelledDateDialog by remember { mutableStateOf(false) }
    var deleteSourceConfirm by remember { mutableStateOf<IncomeSourceEntity?>(null) }
    var deleteEntryConfirm by remember { mutableStateOf<IncomeEntryEntity?>(null) }
    val sortedIncomes = remember(state.incomeEntries) {
        state.incomeEntries.sortedWith(
            compareBy<IncomeEntryEntity> { it.status == "RECEIVED" || it.status == "CANCELLED" }
                .thenBy { DateUtils.parseDisplayOrIso(it.expectedDateIso) ?: LocalDate.MAX }
                .thenBy { it.expectedDateIso }
        )
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddEntryDialog = true },
                modifier = Modifier.testTag("add_income_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Income")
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

            // Summary & Cancelled Tiffin Stepper
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = fin.incomeContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(strings.income, style = MaterialTheme.typography.titleLarge, color = fin.income, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(strings.expected, style = MaterialTheme.typography.labelMedium)
                                Text(
                                    CurrencyUtils.formatRupees(totalExpected),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = fin.income
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(strings.received, style = MaterialTheme.typography.labelMedium)
                                Text(
                                    CurrencyUtils.formatRupees(totalReceived),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Text(
                            "Formula: (Payable − Cancelled) × ₹${rule.tiffinPrice.toInt()} + ₹${rule.additionalIncomePerPayment.toInt()}/payment",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(strings.cancelledTiffins, style = MaterialTheme.typography.labelLarge)
                                    Text("Quick-adjust (e.g. 6 or 7)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onUpdateCancelledCount((currentCancelled - 1).coerceAtLeast(0)) },
                                        modifier = Modifier.testTag("decrement_cancelled_tiffin")
                                    ) {
                                        Icon(Icons.Default.Remove, contentDescription = "Decrease cancelled tiffins")
                                    }
                                    Text(
                                        currentCancelled.toString(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                    IconButton(
                                        onClick = { onUpdateCancelledCount(currentCancelled + 1) },
                                        modifier = Modifier.testTag("increment_cancelled_tiffin")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Increase cancelled tiffins")
                                    }
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { showAddCancelledDateDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Log Cancelled Tiffins by Specific Date")
                        }
                    }
                }
            }

            // Cancelled tiffin date logs
            if (state.cancelledLogs.isNotEmpty()) {
                item {
                    Text("Date-Specific Cancelled Tiffins", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                items(state.cancelledLogs, key = { "log_${it.id}" }) { log ->
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("${DateUtils.formatDisplay(log.dateIso)} • ${log.cancelledCount} tiffin(s)", fontWeight = FontWeight.SemiBold)
                                if (log.note.isNotBlank()) Text(log.note, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { onDeleteCancelledDateLog(log) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete log", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            // Income Entries for Selected Month (sorted by nearest due date)
            item {
                Text("Income Entries (${sortedIncomes.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(sortedIncomes, key = { "inc_${it.id}" }) { entry ->
                val dueStatus = DueDateTracker.evaluate(
                    targetDateIso = entry.expectedDateIso,
                    isPaidOrReceived = entry.status == "RECEIVED",
                    isCancelled = entry.status == "CANCELLED",
                    todayIst = todayIst
                )
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(entry.sourceName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Expected: ${DateUtils.formatDisplay(entry.expectedDateIso)} • ${entry.status}" +
                                        if (entry.isOverride) " (Overridden)" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                DueDateStatusPill(
                                    status = dueStatus,
                                    language = state.preferences.language,
                                    isIncome = true
                                )
                            }
                            Text(
                                CurrencyUtils.formatRupees(if (entry.isOverride && entry.actualReceivedAmount != null) entry.actualReceivedAmount else entry.expectedAmount),
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = fin.income
                            )
                        }
                        if (entry.payableTiffins > 0) {
                            Text(
                                "Tiffins: ${entry.payableTiffins} − ${entry.cancelledTiffins} cancelled × ₹${entry.tiffinPrice.toInt()} + ₹${entry.additionalIncome.toInt()}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (entry.actualReceivedAmount != null) {
                            Text(
                                "Actual Received: ${CurrencyUtils.formatRupees(entry.actualReceivedAmount)} (${entry.receivedDateIso?.let { DateUtils.formatDisplay(it) } ?: ""})",
                                style = MaterialTheme.typography.bodySmall,
                                color = fin.income
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (entry.status != "RECEIVED") {
                                AssistChip(
                                    onClick = {
                                        onSaveEntry(
                                            entry.copy(
                                                status = "RECEIVED",
                                                actualReceivedAmount = entry.actualReceivedAmount ?: entry.expectedAmount,
                                                receivedDateIso = DateUtils.toIso(LocalDate.now())
                                            )
                                        )
                                    },
                                    label = { Text("Mark Received") },
                                    leadingIcon = { Icon(Icons.Default.CheckCircle, contentDescription = "Receive") }
                                )
                            }
                            AssistChip(
                                onClick = { editingEntry = entry },
                                label = { Text("Edit / Override") },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = "Edit") }
                            )
                            IconButton(onClick = { deleteEntryConfirm = entry }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            // Income Sources
            item {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Configured Income Sources", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TextButton(onClick = {
                        showSourceDialog = IncomeSourceEntity(
                            name = "",
                            frequency = IncomeFrequency.MONTHLY.name,
                            fixedAmount = 1000.0,
                            startDateIso = DateUtils.toIso(LocalDate.now())
                        )
                    }) {
                        Text("+ Add Source")
                    }
                }
            }
            items(state.incomeSources, key = { "src_${it.id}" }) { src ->
                Card(shape = RoundedCornerShape(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(src.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (src.isTiffinBased) {
                                    "Tiffin Cycle • ${src.paymentDay1}th & ${src.paymentDay2}th • ₹${src.pricePerTiffin.toInt()}/tiffin"
                                } else {
                                    "${src.frequency} • ${CurrencyUtils.formatRupees(src.fixedAmount)}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row {
                            IconButton(onClick = { showSourceDialog = src }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit source")
                            }
                            IconButton(onClick = { deleteSourceConfirm = src }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete source", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    // Edit / Override Income Entry Dialog
    editingEntry?.let { entry ->
        var expectedDateTxt by remember { mutableStateOf(DateUtils.formatDisplay(entry.expectedDateIso)) }
        var cancelledTxt by remember { mutableStateOf(entry.cancelledTiffins.toString()) }
        var actualAmtTxt by remember { mutableStateOf((entry.actualReceivedAmount ?: entry.expectedAmount).toString()) }
        var isOverride by remember { mutableStateOf(entry.isOverride) }
        var noteTxt by remember { mutableStateOf(entry.notes) }

        AlertDialog(
            onDismissRequest = { editingEntry = null },
            title = { Text("Edit / Override Income") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = expectedDateTxt,
                        onValueChange = { expectedDateTxt = it },
                        label = { Text("Expected Date (DD-MM-YYYY)") },
                        singleLine = true
                    )
                    if (entry.payableTiffins > 0) {
                        OutlinedTextField(
                            value = cancelledTxt,
                            onValueChange = { cancelledTxt = it.filter(Char::isDigit) },
                            label = { Text("Cancelled Tiffins") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = actualAmtTxt,
                        onValueChange = { actualAmtTxt = it },
                        label = { Text("Actual Received Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isOverride, onCheckedChange = { isOverride = it })
                        Text("Override expected income with actual received")
                    }
                    OutlinedTextField(
                        value = noteTxt,
                        onValueChange = { noteTxt = it },
                        label = { Text("Notes") }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val parsedDate = DateUtils.parseDisplayOrIso(expectedDateTxt)
                    val dateIso = parsedDate?.let { DateUtils.toIso(it) } ?: entry.expectedDateIso
                    val cancelled = cancelledTxt.toIntOrNull() ?: entry.cancelledTiffins
                    val actualAmt = actualAmtTxt.toDoubleOrNull()
                    val newExpected = if (entry.payableTiffins > 0) {
                        ((entry.payableTiffins - cancelled).coerceAtLeast(0) * entry.tiffinPrice) + entry.additionalIncome
                    } else entry.expectedAmount
                    onSaveEntry(
                        entry.copy(
                            expectedDateIso = dateIso,
                            cancelledTiffins = cancelled,
                            expectedAmount = newExpected,
                            actualReceivedAmount = actualAmt,
                            isOverride = isOverride,
                            status = if (actualAmt != null && actualAmt > 0) "RECEIVED" else entry.status,
                            receivedDateIso = if (actualAmt != null && actualAmt > 0) DateUtils.toIso(LocalDate.now()) else entry.receivedDateIso,
                            notes = noteTxt
                        )
                    )
                    editingEntry = null
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { editingEntry = null }) { Text(strings.cancel) } }
        )
    }

    // Add One-Time / Custom Income Entry Dialog
    if (showAddEntryDialog) {
        var name by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var dateTxt by remember { mutableStateOf(DateUtils.formatDisplay(DateUtils.financialPeriodForMonth(state.selectedMonthKey).first)) }
        var note by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddEntryDialog = false },
            title = { Text("Add Income Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Source / Title") })
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = dateTxt, onValueChange = { dateTxt = it }, label = { Text("Date (DD-MM-YYYY)") })
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Notes") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amount.toDoubleOrNull() ?: 0.0
                    if (name.isNotBlank() && amt > 0.0) {
                        val date = DateUtils.parseDisplayOrIso(dateTxt) ?: LocalDate.now()
                        val iso = DateUtils.toIso(date)
                        onSaveEntry(
                            IncomeEntryEntity(
                                sourceId = 0L,
                                sourceName = name.trim(),
                                monthKey = state.selectedMonthKey,
                                expectedDateIso = iso,
                                expectedAmount = amt,
                                actualReceivedAmount = amt,
                                receivedDateIso = iso,
                                status = "RECEIVED",
                                notes = note,
                                dedupKey = "manual_${System.currentTimeMillis()}"
                            )
                        )
                        showAddEntryDialog = false
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showAddEntryDialog = false }) { Text(strings.cancel) } }
        )
    }

    // Add/Edit Income Source Dialog
    showSourceDialog?.let { src ->
        var name by remember { mutableStateOf(src.name) }
        var selectedFreq by remember { mutableStateOf(IncomeFrequency.entries.firstOrNull { it.name == src.frequency } ?: IncomeFrequency.MONTHLY) }
        var fixedAmt by remember { mutableStateOf(src.fixedAmount.toString()) }
        var isTiffin by remember { mutableStateOf(src.isTiffinBased) }
        var tiffinPrice by remember { mutableStateOf(src.pricePerTiffin.toString()) }
        var tiffinsPerDay by remember { mutableStateOf(src.tiffinsPerDay.toString()) }
        var maxDays by remember { mutableStateOf(src.maxPayableDaysPerPayment.toString()) }
        var addFixed by remember { mutableStateOf(src.additionalFixedIncomePerPayment.toString()) }
        var payDay1 by remember { mutableStateOf(src.paymentDay1.toString()) }
        var payDay2 by remember { mutableStateOf(src.paymentDay2.toString()) }
        var intervalDays by remember { mutableStateOf(src.intervalDays.toString()) }
        var startDateTxt by remember { mutableStateOf(DateUtils.formatDisplay(src.startDateIso)) }
        var endDateTxt by remember { mutableStateOf(src.endDateIso?.let { DateUtils.formatDisplay(it) } ?: "") }

        AlertDialog(
            onDismissRequest = { showSourceDialog = null },
            title = { Text(if (src.id == 0L) "Add Income Source" else "Edit Income Source") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Source Name") })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isTiffin, onCheckedChange = {
                            isTiffin = it
                            if (it) selectedFreq = IncomeFrequency.TIFFIN_CYCLE
                        })
                        Text("Tiffin-based calculation")
                    }
                    if (!isTiffin) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(IncomeFrequency.entries.filter { it != IncomeFrequency.TIFFIN_CYCLE }) { f ->
                                FilterChip(
                                    selected = selectedFreq == f,
                                    onClick = { selectedFreq = f },
                                    label = { Text(f.name) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = fixedAmt,
                            onValueChange = { fixedAmt = it },
                            label = { Text("Amount (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        if (selectedFreq == IncomeFrequency.CUSTOM_INTERVAL) {
                            OutlinedTextField(
                                value = intervalDays,
                                onValueChange = { intervalDays = it.filter(Char::isDigit) },
                                label = { Text("Custom Interval (Days)") }
                            )
                        }
                    } else {
                        OutlinedTextField(value = tiffinPrice, onValueChange = { tiffinPrice = it }, label = { Text("Price per Tiffin (₹)") })
                        OutlinedTextField(value = tiffinsPerDay, onValueChange = { tiffinsPerDay = it }, label = { Text("Tiffins per Day") })
                        OutlinedTextField(value = maxDays, onValueChange = { maxDays = it }, label = { Text("Max Payable Days/Payment") })
                        OutlinedTextField(value = addFixed, onValueChange = { addFixed = it }, label = { Text("Additional Fixed Income (₹)") })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = payDay1, onValueChange = { payDay1 = it }, label = { Text("Pay Day 1") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = payDay2, onValueChange = { payDay2 = it }, label = { Text("Pay Day 2") }, modifier = Modifier.weight(1f))
                        }
                    }
                    OutlinedTextField(value = startDateTxt, onValueChange = { startDateTxt = it }, label = { Text("Start Date (DD-MM-YYYY)") })
                    OutlinedTextField(value = endDateTxt, onValueChange = { endDateTxt = it }, label = { Text("End Date (optional)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        val sDate = DateUtils.parseDisplayOrIso(startDateTxt)?.let { DateUtils.toIso(it) } ?: src.startDateIso
                        val eDate = endDateTxt.takeIf { it.isNotBlank() }?.let { DateUtils.parseDisplayOrIso(it)?.let { d -> DateUtils.toIso(d) } }
                        onSaveSource(
                            src.copy(
                                name = name.trim(),
                                frequency = selectedFreq.name,
                                isTiffinBased = isTiffin,
                                fixedAmount = fixedAmt.toDoubleOrNull() ?: 0.0,
                                pricePerTiffin = tiffinPrice.toDoubleOrNull() ?: 75.0,
                                tiffinsPerDay = tiffinsPerDay.toIntOrNull() ?: 2,
                                maxPayableDaysPerPayment = maxDays.toIntOrNull() ?: 15,
                                additionalFixedIncomePerPayment = addFixed.toDoubleOrNull() ?: 400.0,
                                paymentDay1 = payDay1.toIntOrNull()?.coerceIn(1, 31) ?: 17,
                                paymentDay2 = payDay2.toIntOrNull()?.coerceIn(1, 31) ?: 27,
                                intervalDays = intervalDays.toIntOrNull()?.coerceAtLeast(1) ?: 30,
                                startDateIso = sDate,
                                endDateIso = eDate
                            )
                        )
                        showSourceDialog = null
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showSourceDialog = null }) { Text(strings.cancel) } }
        )
    }

    // Log cancelled tiffins for a specific date
    if (showAddCancelledDateDialog) {
        var dateTxt by remember { mutableStateOf(DateUtils.formatDisplay(DateUtils.financialPeriodForMonth(state.selectedMonthKey).first)) }
        var countTxt by remember { mutableStateOf("1") }
        var noteTxt by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddCancelledDateDialog = false },
            title = { Text("Cancelled Tiffin Date") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = dateTxt, onValueChange = { dateTxt = it }, label = { Text("Date (DD-MM-YYYY)") })
                    OutlinedTextField(value = countTxt, onValueChange = { countTxt = it.filter(Char::isDigit) }, label = { Text("Cancelled Count") })
                    OutlinedTextField(value = noteTxt, onValueChange = { noteTxt = it }, label = { Text("Reason / Note") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val d = DateUtils.parseDisplayOrIso(dateTxt) ?: LocalDate.now()
                    val srcId = state.incomeSources.firstOrNull { it.isTiffinBased }?.id ?: 1L
                    onAddCancelledDateLog(srcId, DateUtils.toIso(d), countTxt.toIntOrNull() ?: 1, noteTxt)
                    showAddCancelledDateDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showAddCancelledDateDialog = false }) { Text(strings.cancel) } }
        )
    }

    deleteSourceConfirm?.let { src ->
        DeleteConfirmDialog(
            title = strings.confirmDeleteTitle,
            message = "${strings.confirmDeleteMessage}\n(${src.name})",
            onConfirm = {
                onDeleteSource(src.id)
                deleteSourceConfirm = null
            },
            onDismiss = { deleteSourceConfirm = null }
        )
    }

    deleteEntryConfirm?.let { entry ->
        DeleteConfirmDialog(
            title = strings.confirmDeleteTitle,
            message = "${strings.confirmDeleteMessage}\n(${entry.sourceName})",
            onConfirm = {
                onDeleteEntry(entry)
                deleteEntryConfirm = null
            },
            onDismiss = { deleteEntryConfirm = null }
        )
    }
}

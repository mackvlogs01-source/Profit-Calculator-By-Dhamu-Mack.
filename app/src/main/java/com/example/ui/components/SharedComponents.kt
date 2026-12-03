package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ExpectedPaymentEntity
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppStrings
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.DateUtils
import com.example.domain.model.DueDateStatus
import com.example.domain.model.DueDateTracker
import com.example.domain.model.DueDateUrgency
import com.example.domain.model.ExpectedPaymentFrequency
import com.example.domain.model.ExpectedPaymentStatus
import com.example.domain.model.ExpectedPaymentType
import com.example.domain.model.IstClockUtils
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.math.max

@Composable
fun MonthYearSelectorBar(
    monthKey: String,
    language: AppLanguage,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonth: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(false) }
    val ym = DateUtils.parseMonthKey(monthKey)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onPreviousMonth,
                modifier = Modifier.testTag("prev_month_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showPicker = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("month_picker_trigger"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.CalendarMonth,
                    contentDescription = "Select month",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = DateUtils.formatMonthTitle(monthKey, language),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            IconButton(
                onClick = onNextMonth,
                modifier = Modifier.testTag("next_month_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
            }
        }
    }

    if (showPicker) {
        var pickedYear by remember { mutableStateOf(ym.year) }
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Select Month & Year") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { pickedYear-- }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous year")
                        }
                        Text(
                            text = pickedYear.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                        IconButton(onClick = { pickedYear++ }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next year")
                        }
                    }
                    for (row in 0 until 4) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (col in 1..3) {
                                val m = row * 3 + col
                                val candidate = DateUtils.monthKey(YearMonth.of(pickedYear, m))
                                val isSelected = candidate == monthKey
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            onSelectMonth(candidate)
                                            showPicker = false
                                        },
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = YearMonth.of(pickedYear, m).month.name.take(3),
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPicker = false }) { Text("Close") }
            }
        )
    }
}

@Composable
fun SectionMetricCard(
    title: String,
    amount: Double,
    subtitle: String,
    accentColor: Color,
    containerColor: Color,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(containerColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = title, tint = accentColor, modifier = Modifier.size(20.dp))
                }
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = CurrencyUtils.formatRupees(amount),
                style = MaterialTheme.typography.titleLarge,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AllocationDonutChart(
    expenses: Double,
    savings: Double,
    extraBudget: Double,
    modifier: Modifier = Modifier
) {
    val fin = LocalFinanceColors.current
    val total = max(1.0, expenses + savings + extraBudget)
    val expSweep by animateFloatAsState(
        targetValue = ((expenses / total) * 360.0).toFloat(),
        animationSpec = tween(550),
        label = "expSweep"
    )
    val savSweep by animateFloatAsState(
        targetValue = ((savings / total) * 360.0).toFloat(),
        animationSpec = tween(550),
        label = "savSweep"
    )
    val extSweep by animateFloatAsState(
        targetValue = ((extraBudget / total) * 360.0).toFloat(),
        animationSpec = tween(550),
        label = "extSweep"
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Canvas(modifier = Modifier.size(116.dp)) {
            val stroke = 22.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            if (expenses + savings + extraBudget <= 0.0) {
                drawArc(
                    color = Color.LightGray.copy(alpha = 0.35f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            } else {
                var start = -90f
                if (expSweep > 0f) {
                    drawArc(
                        color = fin.expense,
                        startAngle = start,
                        sweepAngle = expSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke)
                    )
                    start += expSweep
                }
                if (savSweep > 0f) {
                    drawArc(
                        color = fin.savings,
                        startAngle = start,
                        sweepAngle = savSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke)
                    )
                    start += savSweep
                }
                if (extSweep > 0f) {
                    drawArc(
                        color = fin.extra,
                        startAngle = start,
                        sweepAngle = extSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke)
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
            ChartLegendRow(color = fin.expense, label = "Expenses", amount = expenses)
            ChartLegendRow(color = fin.savings, label = "Savings", amount = savings)
            ChartLegendRow(color = fin.extra, label = "Extra Budget", amount = extraBudget)
        }
    }
}

@Composable
private fun ChartLegendRow(color: Color, label: String, amount: Double) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.bodySmall)
        }
        Text(
            CurrencyUtils.formatRupees(amount),
            style = MaterialTheme.typography.labelLarge,
            fontFamily = JetBrainsMonoFontFamily
        )
    }
}

@Composable
fun MonthlyBarComparisonChart(
    labels: List<String>,
    incomeValues: List<Double>,
    expenseValues: List<Double>,
    savingsValues: List<Double>,
    modifier: Modifier = Modifier
) {
    val fin = LocalFinanceColors.current
    val maxVal = max(1.0, (incomeValues + expenseValues + savingsValues).maxOrNull() ?: 1.0)
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val count = max(1, labels.size)
            val groupW = size.width / count
            val barW = (groupW * 0.22f).coerceAtLeast(8f)
            val chartH = size.height - 10f
            for (i in 0 until count) {
                val baseX = i * groupW + groupW * 0.14f
                val incH = ((incomeValues.getOrElse(i) { 0.0 } / maxVal) * chartH).toFloat()
                val expH = ((expenseValues.getOrElse(i) { 0.0 } / maxVal) * chartH).toFloat()
                val savH = ((savingsValues.getOrElse(i) { 0.0 } / maxVal) * chartH).toFloat()

                drawRect(fin.income, Offset(baseX, chartH - incH), Size(barW, incH))
                drawRect(fin.expense, Offset(baseX + barW + 4f, chartH - expH), Size(barW, expH))
                drawRect(fin.savings, Offset(baseX + (barW + 4f) * 2f, chartH - savH), Size(barW, savH))
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            labels.forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun WarningBanner(text: String, modifier: Modifier = Modifier) {
    val fin = LocalFinanceColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = fin.expenseContainer
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Warning, contentDescription = "Warning", tint = fin.expense)
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = fin.expense, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun DeleteConfirmDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun DueDateStatusPill(
    status: DueDateStatus,
    language: AppLanguage,
    isIncome: Boolean = false,
    useCompletedLabel: Boolean = false,
    modifier: Modifier = Modifier
) {
    val fin = LocalFinanceColors.current
    val label = DueDateTracker.formatBadgeLabel(status, language, isIncome, useCompletedLabel)
    val (bg, fg, icon) = when (status.urgency) {
        DueDateUrgency.PAID -> Triple(fin.dueUpcomingContainer, fin.dueUpcoming, Icons.Default.CheckCircle)
        DueDateUrgency.PARTIAL -> Triple(fin.duePartialContainer, fin.duePartial, Icons.Default.Payments)
        DueDateUrgency.UPCOMING -> Triple(fin.dueUpcomingContainer, fin.dueUpcoming, Icons.Default.Schedule)
        DueDateUrgency.DUE_SOON -> Triple(fin.dueSoonContainer, fin.dueSoon, Icons.Default.Schedule)
        DueDateUrgency.DUE_TODAY -> Triple(fin.dueTodayContainer, fin.dueToday, Icons.Default.Warning)
        DueDateUrgency.OVERDUE -> Triple(fin.dueOverdueContainer, fin.dueOverdue, Icons.Default.Error)
        DueDateUrgency.CANCELLED -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Default.Schedule
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpectedDatePickerDialog(
    initialDateIso: String,
    onDatePickedIso: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val initialDate = DateUtils.parseDisplayOrIso(initialDateIso) ?: IstClockUtils.todayIst()
    val initialMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = {
                val selectedMillis = datePickerState.selectedDateMillis
                val pickedDate = if (selectedMillis != null) {
                    Instant.ofEpochMilli(selectedMillis).atZone(ZoneOffset.UTC).toLocalDate()
                } else {
                    initialDate
                }
                onDatePickedIso(DateUtils.toIso(pickedDate))
            }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DatePicker(state = datePickerState)
    }
}

@Composable
fun ExpectedPaymentFormDialog(
    initialItem: ExpectedPaymentEntity?,
    language: AppLanguage,
    existingExpectedPayments: List<ExpectedPaymentEntity> = emptyList(),
    onSave: (ExpectedPaymentEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = AppStrings.get(language)
    val defaultDateIso = DateUtils.toIso(IstClockUtils.todayIst())
    var paymentType by remember(initialItem) {
        mutableStateOf(
            ExpectedPaymentType.entries.firstOrNull { it.name == initialItem?.paymentType }
                ?: ExpectedPaymentType.EXPECTED_EXPENSE
        )
    }
    var personOrName by remember(initialItem) { mutableStateOf(initialItem?.personOrName ?: "") }
    var amountTxt by remember(initialItem) {
        mutableStateOf(if (initialItem != null && initialItem.amount > 0.0) initialItem.amount.toString() else "")
    }
    var selectedDateIso by remember(initialItem) { mutableStateOf(initialItem?.expectedDateIso ?: defaultDateIso) }
    var notes by remember(initialItem) { mutableStateOf(initialItem?.notes ?: "") }
    var frequency by remember(initialItem) {
        mutableStateOf(
            ExpectedPaymentFrequency.entries.firstOrNull { it.name == initialItem?.frequency }
                ?: ExpectedPaymentFrequency.ONE_TIME
        )
    }
    var customDaysTxt by remember(initialItem) {
        mutableStateOf((initialItem?.customIntervalDays ?: 7).toString())
    }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialItem == null || initialItem.id == 0L) strings.addExpectedPaymentCta.removePrefix("+ ").trim()
                else "${strings.edit} • ${initialItem.personOrName}"
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = paymentType == ExpectedPaymentType.EXPECTED_INCOME,
                        onClick = { paymentType = ExpectedPaymentType.EXPECTED_INCOME },
                        label = { Text(strings.expectedIncomeTitle) },
                        modifier = Modifier.testTag("ep_type_income")
                    )
                    FilterChip(
                        selected = paymentType == ExpectedPaymentType.EXPECTED_EXPENSE,
                        onClick = { paymentType = ExpectedPaymentType.EXPECTED_EXPENSE },
                        label = { Text(strings.expectedExpenseTitle) },
                        modifier = Modifier.testTag("ep_type_expense")
                    )
                }

                OutlinedTextField(
                    value = personOrName,
                    onValueChange = { personOrName = it },
                    label = { Text(strings.personOrPaymentNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ep_name_input")
                )

                OutlinedTextField(
                    value = amountTxt,
                    onValueChange = { amountTxt = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ep_amount_input")
                )

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth().testTag("ep_date_picker_button")
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = strings.pickDateLabel)
                    Spacer(Modifier.width(8.dp))
                    Text("${strings.pickDateLabel}: ${DateUtils.formatDisplay(selectedDateIso)}")
                }

                Text(strings.repeatFrequencyLabel, style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val freqLabels = listOf(
                        ExpectedPaymentFrequency.ONE_TIME to strings.freqOneTime,
                        ExpectedPaymentFrequency.DAILY to strings.freqDaily,
                        ExpectedPaymentFrequency.WEEKLY to strings.freqWeekly,
                        ExpectedPaymentFrequency.MONTHLY to strings.freqMonthly,
                        ExpectedPaymentFrequency.CUSTOM to strings.freqCustom
                    )
                    items(freqLabels) { (f, label) ->
                        FilterChip(
                            selected = frequency == f,
                            onClick = { frequency = f },
                            label = { Text(label) },
                            modifier = Modifier.testTag("ep_freq_${f.name}")
                        )
                    }
                }

                if (frequency == ExpectedPaymentFrequency.CUSTOM) {
                    OutlinedTextField(
                        value = customDaysTxt,
                        onValueChange = { customDaysTxt = it.filter(Char::isDigit) },
                        label = { Text("Repeat Interval (Days)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ep_custom_days_input")
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(strings.notesOptionalLabel) },
                    modifier = Modifier.fillMaxWidth().testTag("ep_notes_input")
                )

                val parsedAmtPreview = amountTxt.toDoubleOrNull() ?: 0.0
                val trimmedNamePreview = personOrName.trim().lowercase()
                val isDuplicatePreview = trimmedNamePreview.isNotBlank() && existingExpectedPayments.any { existing ->
                    existing.id != (initialItem?.id ?: 0L) &&
                        existing.paymentType == paymentType.name &&
                        existing.personOrName.trim().lowercase() == trimmedNamePreview &&
                        existing.expectedDateIso == selectedDateIso &&
                        (existing.status != ExpectedPaymentStatus.COMPLETED.name ||
                            kotlin.math.abs(existing.amount - parsedAmtPreview) < 0.01)
                }
                if (isDuplicatePreview) {
                    Text(
                        text = strings.duplicateExpectedPaymentWarning,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("ep_duplicate_warning")
                    )
                }
            }
        },
        confirmButton = {
            val parsedAmt = amountTxt.toDoubleOrNull() ?: 0.0
            val trimmedName = personOrName.trim().lowercase()
            val isDuplicate = trimmedName.isNotBlank() && existingExpectedPayments.any { existing ->
                existing.id != (initialItem?.id ?: 0L) &&
                    existing.paymentType == paymentType.name &&
                    existing.personOrName.trim().lowercase() == trimmedName &&
                    existing.expectedDateIso == selectedDateIso &&
                    (existing.status != ExpectedPaymentStatus.COMPLETED.name ||
                        kotlin.math.abs(existing.amount - parsedAmt) < 0.01)
            }
            Button(
                onClick = {
                    if (personOrName.isNotBlank() && parsedAmt > 0.0 && !isDuplicate) {
                        val base = initialItem ?: ExpectedPaymentEntity(
                            paymentType = paymentType.name,
                            personOrName = personOrName.trim(),
                            amount = parsedAmt,
                            expectedDateIso = selectedDateIso,
                            monthKey = selectedDateIso.take(7),
                            createdAtIso = defaultDateIso
                        )
                        onSave(
                            base.copy(
                                paymentType = paymentType.name,
                                personOrName = personOrName.trim(),
                                amount = parsedAmt,
                                expectedDateIso = selectedDateIso,
                                frequency = frequency.name,
                                customIntervalDays = customDaysTxt.toIntOrNull()?.coerceAtLeast(1) ?: 7,
                                notes = notes.trim(),
                                monthKey = selectedDateIso.take(7)
                            )
                        )
                    }
                },
                enabled = personOrName.isNotBlank() && parsedAmt > 0.0 && !isDuplicate,
                modifier = Modifier.testTag("ep_save_button")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )

    if (showDatePicker) {
        ExpectedDatePickerDialog(
            initialDateIso = selectedDateIso,
            onDatePickedIso = {
                selectedDateIso = it
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }
}

@Composable
fun ExpectedPartialPaymentDialog(
    item: ExpectedPaymentEntity,
    language: AppLanguage,
    onConfirmPartial: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = AppStrings.get(language)
    val remaining = (item.amount - item.paidAmount).coerceAtLeast(0.0)
    var partialTxt by remember(item) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.partialPaymentLabel} – ${item.personOrName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Total: ${CurrencyUtils.formatRupees(item.amount)}")
                Text("Already Settled: ${CurrencyUtils.formatRupees(item.paidAmount)}")
                Text(
                    "${strings.remainingUnpaidLabel}: ${CurrencyUtils.formatRupees(remaining)}",
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = partialTxt,
                    onValueChange = { partialTxt = it },
                    label = { Text("Pay / Receive Now (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ep_partial_amount_input")
                )
            }
        },
        confirmButton = {
            val entered = partialTxt.toDoubleOrNull() ?: 0.0
            Button(
                onClick = {
                    if (entered > 0.0) {
                        onConfirmPartial(entered.coerceAtMost(remaining))
                    }
                },
                enabled = entered > 0.0 && remaining > 0.01,
                modifier = Modifier.testTag("ep_partial_confirm_button")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun ExpectedPaymentItemCard(
    item: ExpectedPaymentEntity,
    language: AppLanguage,
    todayIst: LocalDate,
    onMarkSettled: () -> Unit,
    onOpenPartial: () -> Unit,
    onReschedule: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = AppStrings.get(language)
    val fin = LocalFinanceColors.current
    val isIncome = item.paymentType == ExpectedPaymentType.EXPECTED_INCOME.name
    val isCompleted = item.status == ExpectedPaymentStatus.COMPLETED.name
    val isPartial = item.status == ExpectedPaymentStatus.PARTIAL.name
    val remaining = (item.amount - item.paidAmount).coerceAtLeast(0.0)
    val dueStatus = DueDateTracker.evaluate(
        targetDateIso = item.expectedDateIso,
        isPaidOrReceived = isCompleted,
        isPartial = isPartial,
        todayIst = todayIst
    )
    val freqLabel = when (ExpectedPaymentFrequency.entries.firstOrNull { it.name == item.frequency }) {
        ExpectedPaymentFrequency.DAILY -> strings.freqDaily
        ExpectedPaymentFrequency.WEEKLY -> strings.freqWeekly
        ExpectedPaymentFrequency.MONTHLY -> strings.freqMonthly
        ExpectedPaymentFrequency.CUSTOM -> "${strings.freqCustom} (${item.customIntervalDays}d)"
        else -> strings.freqOneTime
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("expected_payment_card_${item.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = item.personOrName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${if (isIncome) strings.expectedIncomeTitle else strings.expectedExpenseTitle} • ${DateUtils.formatDisplay(item.expectedDateIso)} • $freqLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DueDateStatusPill(
                        status = dueStatus,
                        language = language,
                        isIncome = isIncome,
                        useCompletedLabel = true
                    )
                    if (item.notes.isNotBlank()) {
                        Text(
                            text = item.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = CurrencyUtils.formatRupees(item.amount),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (isIncome) fin.income else fin.expense
                    )
                    if (item.paidAmount > 0.0 && !isCompleted) {
                        Text(
                            text = "${strings.paid}: ${CurrencyUtils.formatRupees(item.paidAmount)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = fin.duePartial
                        )
                        Text(
                            text = "${strings.remainingUnpaidLabel}: ${CurrencyUtils.formatRupees(remaining)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isIncome) fin.income else fin.expense
                        )
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!isCompleted) {
                    item {
                        AssistChip(
                            onClick = onMarkSettled,
                            label = { Text(if (isIncome) strings.markReceivedLabel else strings.markPaidLabel) },
                            leadingIcon = { Icon(Icons.Default.Check, contentDescription = null) },
                            modifier = Modifier.testTag("ep_settle_btn_${item.id}")
                        )
                    }
                    item {
                        AssistChip(
                            onClick = onOpenPartial,
                            label = { Text(strings.partialPaymentLabel) },
                            leadingIcon = { Icon(Icons.Default.Payments, contentDescription = null) },
                            modifier = Modifier.testTag("ep_partial_btn_${item.id}")
                        )
                    }
                    item {
                        AssistChip(
                            onClick = onReschedule,
                            label = { Text(strings.rescheduleLabel) },
                            leadingIcon = { Icon(Icons.Default.EventRepeat, contentDescription = null) },
                            modifier = Modifier.testTag("ep_reschedule_btn_${item.id}")
                        )
                    }
                }
                item {
                    AssistChip(
                        onClick = onEdit,
                        label = { Text(strings.edit) },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = strings.edit) },
                        modifier = Modifier.testTag("ep_edit_btn_${item.id}")
                    )
                }
                item {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("ep_delete_btn_${item.id}")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

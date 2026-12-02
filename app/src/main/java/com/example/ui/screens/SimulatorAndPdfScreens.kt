package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.engine.FinancialRuleEngine
import com.example.domain.model.AppStrings
import com.example.domain.model.CurrencyUtils
import com.example.service.PdfReportGenerator
import com.example.service.PdfReportSections
import com.example.ui.components.MonthlyBarComparisonChart
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.DashboardUiState
import com.example.ui.viewmodel.PdfPreviewState

@Composable
fun FinancialSimulatorScreen(state: DashboardUiState) {
    val strings = AppStrings.get(state.preferences.language)
    val fin = LocalFinanceColors.current
    val baseRule = state.activeRuleSet

    var cancelledTiffins by remember { mutableFloatStateOf(baseRule.defaultMonthlyCancelledTiffins.toFloat()) }
    var extraFixedIncome by remember { mutableStateOf("0") }
    var simulatedExpenses by remember { mutableStateOf((state.currentSnapshot?.totalExpenses ?: 2415.0).toInt().toString()) }
    var savingsPct by remember { mutableFloatStateOf(baseRule.savingsPercentage.toFloat()) }
    var maxBasicSav by remember { mutableStateOf(baseRule.maxBasicSavings.toInt().toString()) }
    var maxExtraBudget by remember { mutableStateOf(baseRule.maxExtraExpenseBudget.toInt().toString()) }

    val baseTiffinIncome = FinancialRuleEngine.calculateTiffinIncome(
        payableTiffins = baseRule.maxPayableDaysPerPayment * baseRule.tiffinsPerDay * 2,
        cancelledTiffins = cancelledTiffins.toInt(),
        tiffinPrice = baseRule.tiffinPrice,
        additionalIncome = baseRule.additionalIncomePerPayment * 2
    ) + (extraFixedIncome.toDoubleOrNull() ?: 0.0)

    val customRule = baseRule.copy(
        savingsPercentage = savingsPct.toDouble(),
        maxBasicSavings = maxBasicSav.toDoubleOrNull() ?: baseRule.maxBasicSavings,
        maxExtraExpenseBudget = maxExtraBudget.toDoubleOrNull() ?: baseRule.maxExtraExpenseBudget
    )
    val expVal = simulatedExpenses.toDoubleOrNull() ?: 0.0

    val customResult = FinancialRuleEngine.calculateSavings(baseTiffinIncome, expVal, customRule)
    val bestCaseIncome = FinancialRuleEngine.calculateTiffinIncome(
        payableTiffins = baseRule.maxPayableDaysPerPayment * baseRule.tiffinsPerDay * 2,
        cancelledTiffins = 0,
        tiffinPrice = baseRule.tiffinPrice,
        additionalIncome = baseRule.additionalIncomePerPayment * 2
    ) + (extraFixedIncome.toDoubleOrNull() ?: 0.0)
    val bestCaseResult = FinancialRuleEngine.calculateSavings(bestCaseIncome, expVal * 0.85, customRule)
    val worstCaseIncome = FinancialRuleEngine.calculateTiffinIncome(
        payableTiffins = baseRule.maxPayableDaysPerPayment * baseRule.tiffinsPerDay * 2,
        cancelledTiffins = 16,
        tiffinPrice = baseRule.tiffinPrice,
        additionalIncome = baseRule.additionalIncomePerPayment * 2
    )
    val worstCaseResult = FinancialRuleEngine.calculateSavings(worstCaseIncome, expVal * 1.25, customRule)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(strings.simulator, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("What-if sandbox (never modifies saved records)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // Quick Presets
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    OutlinedButton(onClick = {
                        cancelledTiffins = 0f
                        simulatedExpenses = "2000"
                    }) { Text("Best Case Preset") }
                }
                item {
                    OutlinedButton(onClick = {
                        cancelledTiffins = baseRule.defaultMonthlyCancelledTiffins.toFloat()
                        simulatedExpenses = (state.currentSnapshot?.totalExpenses ?: 2415.0).toInt().toString()
                    }) { Text("Current Baseline") }
                }
                item {
                    OutlinedButton(onClick = {
                        cancelledTiffins = 15f
                        simulatedExpenses = "3600"
                    }) { Text("Worst Case Preset") }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Cancelled Tiffins: ${cancelledTiffins.toInt()} (Income: ${CurrencyUtils.formatRupees(baseTiffinIncome)})", fontWeight = FontWeight.SemiBold)
                    Slider(
                        value = cancelledTiffins,
                        onValueChange = { cancelledTiffins = it },
                        valueRange = 0f..30f,
                        modifier = Modifier.testTag("sim_cancelled_slider")
                    )
                    Text("Savings %: ${savingsPct.toInt()}%", fontWeight = FontWeight.SemiBold)
                    Slider(value = savingsPct, onValueChange = { savingsPct = it }, valueRange = 10f..90f)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = simulatedExpenses,
                            onValueChange = { simulatedExpenses = it },
                            label = { Text("Monthly Expenses (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = extraFixedIncome,
                            onValueChange = { extraFixedIncome = it },
                            label = { Text("Bonus Income (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = maxBasicSav,
                            onValueChange = { maxBasicSav = it },
                            label = { Text("Max Basic Sav (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxExtraBudget,
                            onValueChange = { maxExtraBudget = it },
                            label = { Text("Max Extra Budget (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Instant Projection Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = fin.savingsContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Custom Scenario Projection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = fin.savings)
                    SimRow("Monthly Income", CurrencyUtils.formatRupees(baseTiffinIncome))
                    SimRow("Monthly Expenses", CurrencyUtils.formatRupees(expVal))
                    SimRow("Monthly Final Savings", CurrencyUtils.formatRupees(customResult.finalSavings), bold = true)
                    SimRow("12-Month Annual Savings Projection", CurrencyUtils.formatRupees(customResult.finalSavings * 12), bold = true)
                    SimRow("Monthly Extra Expense Budget", CurrencyUtils.formatRupees(customResult.allocatedExtraBudget))
                    SimRow("Monthly Freely Spendable", CurrencyUtils.formatRupees(customResult.freelySpendableBudget))
                }
            }
        }

        // Scenario Comparison
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Scenario Comparison (Monthly)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    MonthlyBarComparisonChart(
                        labels = listOf("Best Case", "Custom", "Worst Case"),
                        incomeValues = listOf(bestCaseIncome, baseTiffinIncome, worstCaseIncome),
                        expenseValues = listOf(expVal * 0.85, expVal, expVal * 1.25),
                        savingsValues = listOf(bestCaseResult.finalSavings, customResult.finalSavings, worstCaseResult.finalSavings)
                    )
                    SimRow("Best Case Annual Savings", CurrencyUtils.formatRupees(bestCaseResult.finalSavings * 12))
                    SimRow("Custom Annual Savings", CurrencyUtils.formatRupees(customResult.finalSavings * 12))
                    SimRow("Worst Case Annual Savings", CurrencyUtils.formatRupees(worstCaseResult.finalSavings * 12))
                }
            }
        }
    }
}

@Composable
private fun SimRow(label: String, value: String, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(value, fontFamily = JetBrainsMonoFontFamily, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
fun PdfReportsScreen(
    state: DashboardUiState,
    pdfState: PdfPreviewState,
    onGeneratePdf: (String, String, String, PdfReportSections) -> Unit,
    onDownloadPdf: () -> Unit
) {
    val context = LocalContext.current
    val strings = AppStrings.get(state.preferences.language)

    var reportMode by remember { mutableStateOf("MONTH") } // MONTH, ANNUAL, RANGE
    var startMonth by remember(state.selectedMonthKey) { mutableStateOf(state.selectedMonthKey) }
    var endMonth by remember(state.selectedMonthKey) { mutableStateOf(state.selectedMonthKey) }
    var selectedYear by remember { mutableStateOf(state.selectedMonthKey.take(4)) }

    var secSummary by remember { mutableStateOf(true) }
    var secIncome by remember { mutableStateOf(true) }
    var secExpenses by remember { mutableStateOf(true) }
    var secSavings by remember { mutableStateOf(true) }
    var secExtra by remember { mutableStateOf(true) }
    var secRules by remember { mutableStateOf(true) }
    var secCharts by remember { mutableStateOf(true) }
    var secComparison by remember { mutableStateOf(true) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(strings.pdfReports, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("A4 offline PDF with Gujarati Unicode & ₹ support", style = MaterialTheme.typography.bodySmall)
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("MONTH" to "Monthly PDF", "ANNUAL" to "Annual PDF", "RANGE" to "Custom Range")) { (m, label) ->
                    FilterChip(selected = reportMode == m, onClick = { reportMode = m }, label = { Text(label) })
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (reportMode) {
                        "MONTH" -> {
                            OutlinedTextField(
                                value = startMonth,
                                onValueChange = {
                                    startMonth = it
                                    endMonth = it
                                },
                                label = { Text("Month (YYYY-MM)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        "ANNUAL" -> {
                            OutlinedTextField(
                                value = selectedYear,
                                onValueChange = { selectedYear = it.filter(Char::isDigit).take(4) },
                                label = { Text("Year (YYYY)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        "RANGE" -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = startMonth,
                                    onValueChange = { startMonth = it },
                                    label = { Text("From (YYYY-MM)") },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = endMonth,
                                    onValueChange = { endMonth = it },
                                    label = { Text("To (YYYY-MM)") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Text("Select PDF Sections:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    SectionCheck("Summary Table & Cumulative Savings", secSummary) { secSummary = it }
                    SectionCheck("Income Breakdown & Payment Dates", secIncome) { secIncome = it }
                    SectionCheck("One-Time & Recurring Expenses", secExpenses) { secExpenses = it }
                    SectionCheck("Detailed Savings Calculations", secSavings) { secSavings = it }
                    SectionCheck("Extra Expense Calculations", secExtra) { secExtra = it }
                    SectionCheck("Applied Financial Rules", secRules) { secRules = it }
                    SectionCheck("Pie Chart & Bar Chart", secCharts) { secCharts = it }
                    SectionCheck("Previous Month Comparisons", secComparison) { secComparison = it }

                    Button(
                        onClick = {
                            val s = if (reportMode == "ANNUAL") "$selectedYear-01" else startMonth
                            val e = if (reportMode == "ANNUAL") "$selectedYear-12" else if (reportMode == "MONTH") startMonth else endMonth
                            onGeneratePdf(
                                reportMode,
                                s,
                                e,
                                PdfReportSections(
                                    includeSummaryTable = secSummary,
                                    includeIncomeBreakdown = secIncome,
                                    includeExpenses = secExpenses,
                                    includeSavingsCalculations = secSavings,
                                    includeExtraExpenseCalculations = secExtra,
                                    includeAppliedRules = secRules,
                                    includeCharts = secCharts,
                                    includeComparisonAndCumulative = secComparison
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("generate_pdf_button")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Generate")
                        Spacer(Modifier.width(8.dp))
                        Text(strings.exportPdf)
                    }
                }
            }
        }

        if (pdfState.isGenerating) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator()
                }
            }
        }

        pdfState.generatedFile?.let { file ->
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDownloadPdf, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Download, contentDescription = "Save")
                        Spacer(Modifier.width(4.dp))
                        Text("Save")
                    }
                    OutlinedButton(onClick = { PdfReportGenerator.sharePdf(context, file) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Share, contentDescription = "Share")
                        Spacer(Modifier.width(4.dp))
                        Text(strings.share)
                    }
                    OutlinedButton(onClick = { PdfReportGenerator.printPdf(context, file, file.name) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Print, contentDescription = "Print")
                        Spacer(Modifier.width(4.dp))
                        Text(strings.print)
                    }
                }
            }
        }

        if (pdfState.previewPages.isNotEmpty()) {
            item {
                Text("${strings.preview} (${pdfState.previewPages.size} page(s))", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(pdfState.previewPages) { bmp ->
                Card(shape = RoundedCornerShape(14.dp), elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "PDF Page Preview",
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(595f / 842f),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCheck(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

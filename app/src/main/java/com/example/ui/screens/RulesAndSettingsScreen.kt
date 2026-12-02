package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.CustomRuleEntity
import com.example.data.local.FinancialRuleSetEntity
import com.example.domain.engine.FinancialRuleEngine
import com.example.domain.engine.RuleValidationResult
import com.example.domain.model.AppStrings
import com.example.domain.model.ConditionLogicalOp
import com.example.domain.model.ConditionOperator
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.RuleActionOp
import com.example.domain.model.RuleScope
import com.example.domain.model.RuleStepType
import com.example.domain.model.RuleTargetField
import com.example.ui.components.WarningBanner
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.DashboardUiState

@Composable
fun RulesAndSettingsScreen(
    state: DashboardUiState,
    onSaveNewRuleVersion: (FinancialRuleSetEntity, Boolean, (RuleValidationResult) -> Unit) -> Unit,
    onActivateVersion: (FinancialRuleSetEntity) -> Unit,
    onSaveCustomRule: (CustomRuleEntity, (RuleValidationResult) -> Unit) -> Unit,
    onDeleteCustomRule: (Long) -> Unit
) {
    val strings = AppStrings.get(state.preferences.language)
    val fin = LocalFinanceColors.current

    var draft by remember(state.activeRuleSet.id) { mutableStateOf(state.activeRuleSet) }
    val undoStack = remember { mutableStateListOf<FinancialRuleSetEntity>() }
    val redoStack = remember { mutableStateListOf<FinancialRuleSetEntity>() }

    fun updateDraft(mutator: (FinancialRuleSetEntity) -> FinancialRuleSetEntity) {
        undoStack.add(draft)
        redoStack.clear()
        draft = mutator(draft)
    }

    var effectiveMonthTxt by remember { mutableStateOf(state.selectedMonthKey) }
    var recalcHistorical by remember { mutableStateOf(false) }
    var validationErrors by remember { mutableStateOf<List<String>>(emptyList()) }
    var editingCustomRule by remember { mutableStateOf<CustomRuleEntity?>(null) }

    // Live calculation preview using current selected month's income & expenses
    val previewIncome = state.currentSnapshot?.expectedIncome ?: 4850.0
    val previewExpenses = state.currentSnapshot?.totalExpenses ?: 4225.0
    val previewValidation = FinancialRuleEngine.validateRuleSet(draft)
    val livePreview = remember(draft, previewIncome, previewExpenses, state.customRules) {
        FinancialRuleEngine.calculateSavings(
            totalIncome = previewIncome,
            totalExpenses = previewExpenses,
            ruleSet = draft,
            customRules = state.customRules,
            monthKey = state.selectedMonthKey,
            cancelledTiffins = draft.defaultMonthlyCancelledTiffins
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(strings.rulesAndSettings, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Active Rule v${state.activeRuleSet.versionNumber}", style = MaterialTheme.typography.bodySmall)
                }
                Row {
                    IconButton(
                        enabled = undoStack.isNotEmpty(),
                        onClick = {
                            if (undoStack.isNotEmpty()) {
                                redoStack.add(draft)
                                draft = undoStack.removeAt(undoStack.lastIndex)
                            }
                        },
                        modifier = Modifier.testTag("rules_undo_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = strings.undo)
                    }
                    IconButton(
                        enabled = redoStack.isNotEmpty(),
                        onClick = {
                            if (redoStack.isNotEmpty()) {
                                undoStack.add(draft)
                                draft = redoStack.removeAt(redoStack.lastIndex)
                            }
                        },
                        modifier = Modifier.testTag("rules_redo_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = strings.redo)
                    }
                    IconButton(
                        onClick = {
                            updateDraft {
                                FinancialRuleSetEntity(
                                    versionNumber = draft.versionNumber,
                                    effectiveFromMonth = state.selectedMonthKey,
                                    applyScope = RuleScope.ALL_MONTHS.name,
                                    createdAtIso = draft.createdAtIso,
                                    note = "Reset to defaults"
                                )
                            }
                        },
                        modifier = Modifier.testTag("rules_reset_button")
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = strings.resetDefault)
                    }
                }
            }
        }

        if (!previewValidation.isValid || validationErrors.isNotEmpty()) {
            item {
                WarningBanner((previewValidation.errors + validationErrors).distinct().joinToString("\n"))
            }
        }

        // Live Calculation Preview Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = fin.savingsContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Live Calculation Preview (${state.selectedMonthKey})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = fin.savings)
                    PreviewLine("Income / Expenses", "${CurrencyUtils.formatRupees(previewIncome)} / ${CurrencyUtils.formatRupees(previewExpenses)}")
                    PreviewLine("Basic Savings", CurrencyUtils.formatRupees(livePreview.basicSavings))
                    PreviewLine("Target Adj / Overflow", "+${CurrencyUtils.formatRupees(livePreview.adjustmentTransferToSavings)} / +${CurrencyUtils.formatRupees(livePreview.overflowTransferToSavings)}")
                    PreviewLine("Final Savings", CurrencyUtils.formatRupees(livePreview.finalSavings), bold = true)
                    PreviewLine("Extra Budget (Spendable)", "${CurrencyUtils.formatRupees(livePreview.allocatedExtraBudget)} (${CurrencyUtils.formatRupees(livePreview.freelySpendableBudget)})")
                }
            }
        }

        // 15 Editable Financial Parameters
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Income & Tiffin Rules", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Tiffin Price (₹)", draft.tiffinPrice, Modifier.weight(1f)) { v -> updateDraft { it.copy(tiffinPrice = v) } }
                        NumField("Tiffins / Day", draft.tiffinsPerDay.toDouble(), Modifier.weight(1f)) { v -> updateDraft { it.copy(tiffinsPerDay = v.toInt()) } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Max Days/Pay", draft.maxPayableDaysPerPayment.toDouble(), Modifier.weight(1f)) { v -> updateDraft { it.copy(maxPayableDaysPerPayment = v.toInt()) } }
                        NumField("Additional Income", draft.additionalIncomePerPayment, Modifier.weight(1f)) { v -> updateDraft { it.copy(additionalIncomePerPayment = v) } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Pay Date 1", draft.paymentDay1.toDouble(), Modifier.weight(1f)) { v -> updateDraft { it.copy(paymentDay1 = v.toInt()) } }
                        NumField("Pay Date 2", draft.paymentDay2.toDouble(), Modifier.weight(1f)) { v -> updateDraft { it.copy(paymentDay2 = v.toInt()) } }
                        NumField("Cancel Tiffins", draft.defaultMonthlyCancelledTiffins.toDouble(), Modifier.weight(1f)) { v -> updateDraft { it.copy(defaultMonthlyCancelledTiffins = v.toInt()) } }
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Savings & Extra Expense Rules", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Savings %", draft.savingsPercentage, Modifier.weight(1f)) { v -> updateDraft { it.copy(savingsPercentage = v) } }
                        NumField("Rounding (₹)", draft.savingsRoundingMultiple, Modifier.weight(1f)) { v -> updateDraft { it.copy(savingsRoundingMultiple = v) } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Min Savings (₹)", draft.minBasicSavings, Modifier.weight(1f)) { v -> updateDraft { it.copy(minBasicSavings = v) } }
                        NumField("Max Savings (₹)", draft.maxBasicSavings, Modifier.weight(1f)) { v -> updateDraft { it.copy(maxBasicSavings = v) } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Target Mult (₹)", draft.savingsTargetMultiple, Modifier.weight(1f)) { v -> updateDraft { it.copy(savingsTargetMultiple = v) } }
                        NumField("Max Adj (₹)", draft.maxAdjustmentTransfer, Modifier.weight(1f)) { v -> updateDraft { it.copy(maxAdjustmentTransfer = v) } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Reserve (₹)", draft.protectedReserve, Modifier.weight(1f)) { v -> updateDraft { it.copy(protectedReserve = v) } }
                        NumField("Max Extra (₹)", draft.maxExtraExpenseBudget, Modifier.weight(1f)) { v -> updateDraft { it.copy(maxExtraExpenseBudget = v) } }
                    }
                }
            }
        }

        // Enable/Disable Rules & Execution Order
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Rule Toggles & Execution Order", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val orderedSteps = draft.executionOrderCsv.split(",").mapNotNull { id ->
                        RuleStepType.entries.firstOrNull { it.id == id.trim() }
                    }.ifEmpty { RuleStepType.entries }

                    orderedSteps.forEachIndexed { idx, step ->
                        val enabled = when (step) {
                            RuleStepType.BASIC_SAVINGS -> draft.enableBasicSavingsRule
                            RuleStepType.SAVINGS_LIMITS -> draft.enableSavingsLimitsRule
                            RuleStepType.TARGET_ADJUSTMENT -> draft.enableTargetAdjustmentRule
                            RuleStepType.EXTRA_BUDGET_OVERFLOW -> draft.enableExtraOverflowRule
                            RuleStepType.CUSTOM_RULES -> draft.enableCustomRules
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${idx + 1}. ${step.name}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    enabled = idx > 0,
                                    onClick = {
                                        val mutable = orderedSteps.toMutableList()
                                        val tmp = mutable[idx - 1]
                                        mutable[idx - 1] = mutable[idx]
                                        mutable[idx] = tmp
                                        updateDraft { it.copy(executionOrderCsv = mutable.joinToString(",") { s -> s.id }) }
                                    }
                                ) { Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up") }
                                IconButton(
                                    enabled = idx < orderedSteps.lastIndex,
                                    onClick = {
                                        val mutable = orderedSteps.toMutableList()
                                        val tmp = mutable[idx + 1]
                                        mutable[idx + 1] = mutable[idx]
                                        mutable[idx] = tmp
                                        updateDraft { it.copy(executionOrderCsv = mutable.joinToString(",") { s -> s.id }) }
                                    }
                                ) { Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down") }
                                Switch(
                                    checked = enabled,
                                    onCheckedChange = { checked ->
                                        updateDraft {
                                            when (step) {
                                                RuleStepType.BASIC_SAVINGS -> it.copy(enableBasicSavingsRule = checked)
                                                RuleStepType.SAVINGS_LIMITS -> it.copy(enableSavingsLimitsRule = checked)
                                                RuleStepType.TARGET_ADJUSTMENT -> it.copy(enableTargetAdjustmentRule = checked)
                                                RuleStepType.EXTRA_BUDGET_OVERFLOW -> it.copy(enableExtraOverflowRule = checked)
                                                RuleStepType.CUSTOM_RULES -> it.copy(enableCustomRules = checked)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Scope, Effective Date, and Save Version
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Effective Month & Save Version", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = effectiveMonthTxt,
                        onValueChange = { effectiveMonthTxt = it },
                        label = { Text("Effective From Month (YYYY-MM)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(RuleScope.entries) { scope ->
                            FilterChip(
                                selected = draft.applyScope == scope.name,
                                onClick = { updateDraft { it.copy(applyScope = scope.name) } },
                                label = { Text(scope.name.replace("_", " ")) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = recalcHistorical, onCheckedChange = { recalcHistorical = it })
                        Text("Recalculate locked historical reports", style = MaterialTheme.typography.bodySmall)
                    }
                    Button(
                        onClick = {
                            val toSave = draft.copy(effectiveFromMonth = effectiveMonthTxt)
                            onSaveNewRuleVersion(toSave, recalcHistorical) { res ->
                                validationErrors = res.errors
                            }
                        },
                        enabled = previewValidation.isValid,
                        modifier = Modifier.fillMaxWidth().testTag("save_rule_version_button")
                    ) {
                        Text("Save New Rule Version")
                    }
                }
            }
        }

        // Custom IF / AND / OR / THEN Rules
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Custom IF / AND / OR / THEN Rules", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = {
                    editingCustomRule = CustomRuleEntity(
                        name = "",
                        priorityOrder = state.customRules.size + 1,
                        cond1LeftMetric = "REMAINING_BALANCE",
                        cond1Operator = ConditionOperator.GT.name,
                        cond1RightValue = 2000.0,
                        targetField = RuleTargetField.FINAL_SAVINGS.name,
                        actionOp = RuleActionOp.ADD.name,
                        actionValue = 100.0
                    )
                }) {
                    Icon(Icons.Default.Add, contentDescription = "Add")
                    Spacer(Modifier.width(4.dp))
                    Text("Add Rule")
                }
            }
        }

        items(state.customRules, key = { it.id }) { cr ->
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${cr.priorityOrder}. ${cr.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Switch(checked = cr.enabled, onCheckedChange = { enabled ->
                            onSaveCustomRule(cr.copy(enabled = enabled)) { validationErrors = it.errors }
                        })
                    }
                    val c2 = if (cr.logicalOp != ConditionLogicalOp.NONE.name) {
                        " ${cr.logicalOp} ${cr.cond2LeftMetric} ${cr.cond2Operator} ${cr.cond2RightValue.toInt()}"
                    } else ""
                    Text(
                        "IF ${cr.cond1LeftMetric} ${cr.cond1Operator} ${cr.cond1RightValue.toInt()}$c2 THEN ${cr.targetField} ${cr.actionOp} ${cr.actionValue}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                    Row {
                        IconButton(onClick = { editingCustomRule = cr }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit")
                        }
                        IconButton(onClick = {
                            onSaveCustomRule(cr.copy(id = 0, name = "${cr.name} (Copy)")) { validationErrors = it.errors }
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate")
                        }
                        IconButton(onClick = { onDeleteCustomRule(cr.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // Rule Version History
        item {
            Text("Rule Version History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        items(state.ruleSetHistory, key = { it.id }) { ver ->
            Card(shape = RoundedCornerShape(14.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Version v${ver.versionNumber}" + if (ver.isActive) " (Active)" else "",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Effective: ${ver.effectiveFromMonth} • Scope: ${ver.applyScope}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (!ver.isActive) {
                        OutlinedButton(onClick = { onActivateVersion(ver) }) {
                            Text("Activate")
                        }
                    }
                }
            }
        }
    }

    // Custom Rule Editor Dialog
    editingCustomRule?.let { cr ->
        var name by remember { mutableStateOf(cr.name) }
        var c1Metric by remember { mutableStateOf(cr.cond1LeftMetric) }
        var c1Op by remember { mutableStateOf(cr.cond1Operator) }
        var c1Val by remember { mutableStateOf(cr.cond1RightValue.toString()) }
        var logicOp by remember { mutableStateOf(cr.logicalOp) }
        var c2Metric by remember { mutableStateOf(cr.cond2LeftMetric) }
        var c2Op by remember { mutableStateOf(cr.cond2Operator) }
        var c2Val by remember { mutableStateOf(cr.cond2RightValue.toString()) }
        var targetField by remember { mutableStateOf(cr.targetField) }
        var actionOp by remember { mutableStateOf(cr.actionOp) }
        var actionVal by remember { mutableStateOf(cr.actionValue.toString()) }

        val metrics = listOf("REMAINING_BALANCE", "TOTAL_INCOME", "TOTAL_EXPENSES", "BASIC_SAVINGS", "EXTRA_BUDGET", "CANCELLED_TIFFINS")

        AlertDialog(
            onDismissRequest = { editingCustomRule = null },
            title = { Text("Custom IF/THEN Rule") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Rule Name") }) }
                    item { Text("IF Metric:", style = MaterialTheme.typography.labelMedium) }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(metrics) { m -> FilterChip(selected = c1Metric == m, onClick = { c1Metric = m }, label = { Text(m) }) }
                        }
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(ConditionOperator.entries) { op ->
                                FilterChip(selected = c1Op == op.name, onClick = { c1Op = op.name }, label = { Text(op.symbol) })
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = c1Val,
                            onValueChange = { c1Val = it },
                            label = { Text("Threshold Value") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(ConditionLogicalOp.entries) { lop ->
                                FilterChip(selected = logicOp == lop.name, onClick = { logicOp = lop.name }, label = { Text(lop.name) })
                            }
                        }
                    }
                    if (logicOp != ConditionLogicalOp.NONE.name) {
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(metrics) { m -> FilterChip(selected = c2Metric == m, onClick = { c2Metric = m }, label = { Text(m) }) }
                            }
                        }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(ConditionOperator.entries) { op ->
                                    FilterChip(selected = c2Op == op.name, onClick = { c2Op = op.name }, label = { Text(op.symbol) })
                                }
                            }
                        }
                        item {
                            OutlinedTextField(
                                value = c2Val,
                                onValueChange = { c2Val = it },
                                label = { Text("Condition 2 Value") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                        }
                    }
                    item { Text("THEN Target & Action:", style = MaterialTheme.typography.labelMedium) }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf(RuleTargetField.FINAL_SAVINGS, RuleTargetField.EXTRA_BUDGET)) { tf ->
                                FilterChip(selected = targetField == tf.name, onClick = { targetField = tf.name }, label = { Text(tf.name) })
                            }
                        }
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(RuleActionOp.entries) { ao ->
                                FilterChip(selected = actionOp == ao.name, onClick = { actionOp = ao.name }, label = { Text(ao.symbol) })
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = actionVal,
                            onValueChange = { actionVal = it },
                            label = { Text("Action Value / %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val updated = cr.copy(
                        name = name.trim(),
                        cond1LeftMetric = c1Metric,
                        cond1Operator = c1Op,
                        cond1RightValue = c1Val.toDoubleOrNull() ?: 0.0,
                        logicalOp = logicOp,
                        cond2LeftMetric = c2Metric,
                        cond2Operator = c2Op,
                        cond2RightValue = c2Val.toDoubleOrNull() ?: 0.0,
                        targetField = targetField,
                        actionOp = actionOp,
                        actionValue = actionVal.toDoubleOrNull() ?: 0.0
                    )
                    onSaveCustomRule(updated) { res ->
                        validationErrors = res.errors
                        if (res.isValid) editingCustomRule = null
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { editingCustomRule = null }) { Text(strings.cancel) } }
        )
    }
}

@Composable
private fun NumField(
    label: String,
    value: Double,
    modifier: Modifier = Modifier,
    onValueChanged: (Double) -> Unit
) {
    val display = if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
    var text by remember(value) { mutableStateOf(display) }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw
            raw.toDoubleOrNull()?.let(onValueChanged)
        },
        label = { Text(label, maxLines = 1) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = modifier
    )
}

@Composable
private fun PreviewLine(label: String, value: String, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
        )
    }
}

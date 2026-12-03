package com.example.domain.engine

import com.example.data.local.CustomRuleEntity
import com.example.data.local.ExpectedPaymentEntity
import com.example.data.local.ExpenseDefinitionEntity
import com.example.data.local.ExpenseOccurrenceEntity
import com.example.data.local.ExtraExpenseEntity
import com.example.data.local.FinancialRuleSetEntity
import com.example.data.local.IncomeEntryEntity
import com.example.data.local.IncomeSourceEntity
import com.example.domain.model.ConditionLogicalOp
import com.example.domain.model.ConditionOperator
import com.example.domain.model.DateUtils
import com.example.domain.model.ExpectedPaymentFrequency
import com.example.domain.model.ExpectedPaymentStatus
import com.example.domain.model.ExpectedPaymentType
import com.example.domain.model.ExpenseFrequency
import com.example.domain.model.ExpenseType
import com.example.domain.model.IncomeFrequency
import com.example.domain.model.RuleActionOp
import com.example.domain.model.RuleScope
import com.example.domain.model.RuleStepType
import com.example.domain.model.RuleTargetField
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round

data class SavingsCalculationResult(
    val totalIncome: Double,
    val totalExpenses: Double,
    val remainingBalance: Double,
    val deficitAmount: Double,
    val basicSavings: Double,
    val adjustmentTransferToSavings: Double,
    val overflowTransferToSavings: Double,
    val customRulesDeltaSavings: Double,
    val finalSavings: Double,
    val allocatedExtraBudget: Double,
    val protectedReserve: Double,
    val freelySpendableBudget: Double,
    val insufficientFundsWarning: Boolean,
    val appliedStepsLog: List<String>
) {
    val isConservationSatisfied: Boolean
        get() = if (remainingBalance >= 0.0) {
            kotlin.math.abs(totalIncome - (totalExpenses + finalSavings + allocatedExtraBudget)) < 0.01
        } else true
}

data class RuleValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)

data class ExpectedPaymentsSummary(
    val totalExpectedIncome: Double = 0.0,
    val totalExpectedExpenses: Double = 0.0,
    val actualReceivedIncome: Double = 0.0,
    val actualPaidExpenses: Double = 0.0,
    val currentActualBalance: Double = 0.0,
    val projectedFutureBalance: Double = 0.0,
    val expectedSavings: Double = 0.0,
    val pendingIncomeCount: Int = 0,
    val pendingExpenseCount: Int = 0
)

object FinancialRuleEngine {

    fun calculateTiffinIncome(
        payableTiffins: Int,
        cancelledTiffins: Int,
        tiffinPrice: Double,
        additionalIncome: Double
    ): Double {
        val netTiffins = (payableTiffins - cancelledTiffins).coerceAtLeast(0)
        return (netTiffins * tiffinPrice.coerceAtLeast(0.0)) + additionalIncome.coerceAtLeast(0.0)
    }

    fun roundToNearestMultiple(value: Double, multiple: Double): Double {
        if (multiple <= 0.0) return round(value)
        return round(value / multiple) * multiple
    }

    fun validateRuleSet(ruleSet: FinancialRuleSetEntity): RuleValidationResult {
        val errors = mutableListOf<String>()
        if (ruleSet.tiffinPrice < 0) errors.add("Tiffin price cannot be negative.")
        if (ruleSet.tiffinsPerDay < 0) errors.add("Tiffins per day cannot be negative.")
        if (ruleSet.maxPayableDaysPerPayment <= 0) errors.add("Max payable days must be greater than 0.")
        if (ruleSet.additionalIncomePerPayment < 0) errors.add("Additional income cannot be negative.")
        if (ruleSet.paymentDay1 !in 1..31 || ruleSet.paymentDay2 !in 1..31) {
            errors.add("Payment dates must be between 1 and 31.")
        }
        if (ruleSet.defaultMonthlyCancelledTiffins < 0) errors.add("Cancelled tiffins cannot be negative.")
        if (ruleSet.savingsPercentage < 0.0 || ruleSet.savingsPercentage > 100.0) {
            errors.add("Savings percentage must be between 0% and 100%.")
        }
        if (ruleSet.minBasicSavings < 0 || ruleSet.maxBasicSavings < 0) {
            errors.add("Basic savings limits cannot be negative.")
        }
        if (ruleSet.minBasicSavings > ruleSet.maxBasicSavings) {
            errors.add("Minimum basic savings cannot exceed maximum basic savings.")
        }
        if (ruleSet.savingsRoundingMultiple <= 0.0) {
            errors.add("Rounding multiple must be greater than 0 (prevents division by zero).")
        }
        if (ruleSet.savingsTargetMultiple <= 0.0) {
            errors.add("Savings target multiple must be greater than 0 (prevents division by zero).")
        }
        if (ruleSet.maxAdjustmentTransfer < 0.0) {
            errors.add("Maximum adjustment transfer cannot be negative.")
        }
        if (ruleSet.protectedReserve < 0.0 || ruleSet.maxExtraExpenseBudget < 0.0) {
            errors.add("Extra budget limits cannot be negative.")
        }
        if (ruleSet.protectedReserve > ruleSet.maxExtraExpenseBudget) {
            errors.add("Protected reserve cannot exceed maximum extra expense budget.")
        }
        return RuleValidationResult(errors.isEmpty(), errors)
    }

    fun validateCustomRules(rules: List<CustomRuleEntity>): RuleValidationResult {
        val errors = mutableListOf<String>()
        rules.forEach { rule ->
            if (rule.name.isBlank()) errors.add("Custom rule name cannot be empty.")
            if (rule.actionValue < 0.0 && rule.actionOp != RuleActionOp.SET.name) {
                errors.add("Rule '${rule.name}': action value cannot be negative.")
            }
            if (rule.actionOp == RuleActionOp.SET.name && rule.actionValue < 0.0) {
                errors.add("Rule '${rule.name}': cannot set negative allocation.")
            }
            if (rule.cond1LeftMetric == rule.targetField &&
                rule.actionOp in listOf(RuleActionOp.ADD.name, RuleActionOp.ADD_PERCENT.name) &&
                rule.cond1Operator in listOf(ConditionOperator.GT.name, ConditionOperator.GTE.name)
            ) {
                // Allowed once per evaluation pass, but warn if circular chain across multiple rules
            }
        }
        // Detect circular dependencies between custom rules (A modifies X when Y, B modifies Y when X)
        val enabled = rules.filter { it.enabled }
        for (i in enabled.indices) {
            for (j in i + 1 until enabled.size) {
                val a = enabled[i]
                val b = enabled[j]
                val aReadsBTarget = a.cond1LeftMetric == b.targetField ||
                    (a.logicalOp != ConditionLogicalOp.NONE.name && a.cond2LeftMetric == b.targetField)
                val bReadsATarget = b.cond1LeftMetric == a.targetField ||
                    (b.logicalOp != ConditionLogicalOp.NONE.name && b.cond2LeftMetric == a.targetField)
                if (aReadsBTarget && bReadsATarget && a.targetField != b.targetField) {
                    errors.add("Circular rule dependency detected between '${a.name}' and '${b.name}'.")
                }
            }
        }
        return RuleValidationResult(errors.isEmpty(), errors)
    }

    fun isRuleApplicableToMonth(
        effectiveFromMonth: String,
        applyScope: String,
        targetMonthKey: String
    ): Boolean {
        return when (applyScope) {
            RuleScope.ALL_MONTHS.name -> true
            RuleScope.SELECTED_MONTH.name -> targetMonthKey == effectiveFromMonth
            RuleScope.FUTURE_MONTHS.name -> targetMonthKey >= effectiveFromMonth
            else -> targetMonthKey >= effectiveFromMonth
        }
    }

    fun calculateSavings(
        totalIncome: Double,
        totalExpenses: Double,
        ruleSet: FinancialRuleSetEntity,
        customRules: List<CustomRuleEntity> = emptyList(),
        monthKey: String = "2026-12",
        cancelledTiffins: Int = 0
    ): SavingsCalculationResult {
        val log = mutableListOf<String>()
        val remaining = totalIncome - totalExpenses

        if (remaining <= 0.0) {
            val deficit = if (remaining < 0.0) -remaining else 0.0
            if (deficit > 0.0) {
                log.add("Rule 1: Deficit of ₹${deficit.toInt()} (expenses exceed income). Savings skipped.")
            } else {
                log.add("Rule 1: Remaining balance is ₹0. Savings skipped.")
            }
            return SavingsCalculationResult(
                totalIncome = totalIncome,
                totalExpenses = totalExpenses,
                remainingBalance = remaining,
                deficitAmount = deficit,
                basicSavings = 0.0,
                adjustmentTransferToSavings = 0.0,
                overflowTransferToSavings = 0.0,
                customRulesDeltaSavings = 0.0,
                finalSavings = 0.0,
                allocatedExtraBudget = 0.0,
                protectedReserve = 0.0,
                freelySpendableBudget = 0.0,
                insufficientFundsWarning = true,
                appliedStepsLog = log
            )
        }

        log.add("Rule 1: Remaining Balance = ₹${totalIncome.toInt()} - ₹${totalExpenses.toInt()} = ₹${remaining.toInt()}")

        var basicSavings = 0.0
        var extraBudget = remaining
        var adjustmentTransfer = 0.0
        var overflowTransfer = 0.0
        var customDeltaSavings = 0.0

        val steps = ruleSet.executionOrderCsv
            .split(",")
            .mapNotNull { id -> RuleStepType.entries.firstOrNull { it.id == id.trim() } }
            .ifEmpty { RuleStepType.entries }

        for (step in steps) {
            when (step) {
                RuleStepType.BASIC_SAVINGS -> {
                    if (ruleSet.enableBasicSavingsRule) {
                        val raw = remaining * (ruleSet.savingsPercentage / 100.0)
                        basicSavings = roundToNearestMultiple(raw, ruleSet.savingsRoundingMultiple)
                            .coerceIn(0.0, remaining)
                        extraBudget = (remaining - basicSavings).coerceAtLeast(0.0)
                        log.add("Rule 2: ${ruleSet.savingsPercentage.toInt()}% of ₹${remaining.toInt()} = ₹$raw -> rounded to ₹${basicSavings.toInt()}")
                    } else {
                        log.add("Rule 2: Basic savings rule disabled.")
                    }
                }

                RuleStepType.SAVINGS_LIMITS -> {
                    if (ruleSet.enableSavingsLimitsRule && ruleSet.enableBasicSavingsRule) {
                        if (remaining < ruleSet.minBasicSavings) {
                            basicSavings = 0.0
                            extraBudget = remaining
                            log.add("Rule 3: Insufficient funds for minimum savings (₹${ruleSet.minBasicSavings.toInt()}). Skipped.")
                        } else {
                            val clamped = basicSavings
                                .coerceAtLeast(ruleSet.minBasicSavings)
                                .coerceAtMost(ruleSet.maxBasicSavings)
                                .coerceAtMost(remaining)
                            if (clamped != basicSavings) {
                                log.add("Rule 3: Basic savings clamped from ₹${basicSavings.toInt()} to ₹${clamped.toInt()}")
                            } else {
                                log.add("Rule 3: Basic savings ₹${basicSavings.toInt()} within limits [₹${ruleSet.minBasicSavings.toInt()}..₹${ruleSet.maxBasicSavings.toInt()}]")
                            }
                            basicSavings = clamped
                            extraBudget = (remaining - basicSavings).coerceAtLeast(0.0)
                        }
                    }
                }

                RuleStepType.TARGET_ADJUSTMENT -> {
                    if (ruleSet.enableTargetAdjustmentRule && basicSavings > 0.0 && ruleSet.savingsTargetMultiple > 0.0) {
                        val mult = ruleSet.savingsTargetMultiple
                        val remainder = basicSavings % mult
                        if (remainder > 0.001) {
                            val nextTarget = ceil(basicSavings / mult) * mult
                            val needed = nextTarget - basicSavings
                            val canProtectReserve = (extraBudget - needed) >= ruleSet.protectedReserve
                            if (needed <= ruleSet.maxAdjustmentTransfer && canProtectReserve && nextTarget <= ruleSet.maxBasicSavings) {
                                adjustmentTransfer = needed
                                extraBudget -= needed
                                log.add("Rule 4: Transferred ₹${needed.toInt()} from extra budget to reach target ₹${nextTarget.toInt()}")
                            } else {
                                log.add("Rule 4: Target ₹${nextTarget.toInt()} skipped (needed ₹${needed.toInt()}, extra budget ₹${extraBudget.toInt()}, reserve ₹${ruleSet.protectedReserve.toInt()})")
                            }
                        }
                    }
                }

                RuleStepType.EXTRA_BUDGET_OVERFLOW -> {
                    if (ruleSet.enableExtraOverflowRule && extraBudget > ruleSet.maxExtraExpenseBudget) {
                        overflowTransfer = extraBudget - ruleSet.maxExtraExpenseBudget
                        extraBudget = ruleSet.maxExtraExpenseBudget
                        log.add("Rule 5: Extra budget exceeded ₹${ruleSet.maxExtraExpenseBudget.toInt()}; overflow ₹${overflowTransfer.toInt()} transferred to savings")
                    }
                }

                RuleStepType.CUSTOM_RULES -> {
                    if (ruleSet.enableCustomRules && customRules.isNotEmpty()) {
                        val currentSavingsBeforeCustom = basicSavings + adjustmentTransfer + overflowTransfer
                        var currentSavings = currentSavingsBeforeCustom
                        val applicable = customRules
                            .filter { it.enabled && isRuleApplicableToMonth(it.effectiveFromMonth, it.applyScope, monthKey) }
                            .sortedBy { it.priorityOrder }

                        for (cr in applicable) {
                            val matches = evaluateCustomCondition(
                                rule = cr,
                                totalIncome = totalIncome,
                                totalExpenses = totalExpenses,
                                remainingBalance = remaining,
                                basicSavings = basicSavings,
                                finalSavings = currentSavings,
                                extraBudget = extraBudget,
                                cancelledTiffins = cancelledTiffins.toDouble()
                            )
                            if (matches) {
                                val applied = applyCustomAction(
                                    rule = cr,
                                    remainingBalance = remaining,
                                    currentSavings = currentSavings,
                                    currentExtra = extraBudget,
                                    protectedReserve = ruleSet.protectedReserve
                                )
                                currentSavings = applied.first
                                extraBudget = applied.second
                                log.add("Custom Rule '${cr.name}' applied -> Savings: ₹${currentSavings.toInt()}, Extra: ₹${extraBudget.toInt()}")
                            }
                        }
                        customDeltaSavings = currentSavings - currentSavingsBeforeCustom
                    }
                }
            }
        }

        val finalSavings = (basicSavings + adjustmentTransfer + overflowTransfer + customDeltaSavings).coerceAtLeast(0.0)
        val allocatedExtra = extraBudget.coerceAtLeast(0.0)
        val effectiveReserve = minOf(ruleSet.protectedReserve, allocatedExtra)
        val freelySpendable = (allocatedExtra - effectiveReserve).coerceAtLeast(0.0)
        val insufficientWarning = allocatedExtra < ruleSet.protectedReserve

        return SavingsCalculationResult(
            totalIncome = totalIncome,
            totalExpenses = totalExpenses,
            remainingBalance = remaining,
            deficitAmount = 0.0,
            basicSavings = basicSavings,
            adjustmentTransferToSavings = adjustmentTransfer,
            overflowTransferToSavings = overflowTransfer,
            customRulesDeltaSavings = customDeltaSavings,
            finalSavings = finalSavings,
            allocatedExtraBudget = allocatedExtra,
            protectedReserve = effectiveReserve,
            freelySpendableBudget = freelySpendable,
            insufficientFundsWarning = insufficientWarning,
            appliedStepsLog = log
        )
    }

    private fun resolveMetricValue(
        metric: String,
        totalIncome: Double,
        totalExpenses: Double,
        remainingBalance: Double,
        basicSavings: Double,
        finalSavings: Double,
        extraBudget: Double,
        cancelledTiffins: Double
    ): Double {
        return when (metric) {
            "TOTAL_INCOME" -> totalIncome
            "TOTAL_EXPENSES" -> totalExpenses
            "REMAINING_BALANCE" -> remainingBalance
            "BASIC_SAVINGS" -> basicSavings
            "FINAL_SAVINGS" -> finalSavings
            "EXTRA_BUDGET" -> extraBudget
            "CANCELLED_TIFFINS" -> cancelledTiffins
            else -> remainingBalance
        }
    }

    private fun compareValues(left: Double, op: String, right: Double): Boolean {
        return when (op) {
            ConditionOperator.GT.name -> left > right
            ConditionOperator.GTE.name -> left >= right
            ConditionOperator.LT.name -> left < right
            ConditionOperator.LTE.name -> left <= right
            ConditionOperator.EQ.name -> kotlin.math.abs(left - right) < 0.01
            ConditionOperator.NEQ.name -> kotlin.math.abs(left - right) >= 0.01
            else -> false
        }
    }

    private fun evaluateCustomCondition(
        rule: CustomRuleEntity,
        totalIncome: Double,
        totalExpenses: Double,
        remainingBalance: Double,
        basicSavings: Double,
        finalSavings: Double,
        extraBudget: Double,
        cancelledTiffins: Double
    ): Boolean {
        val left1 = resolveMetricValue(
            rule.cond1LeftMetric, totalIncome, totalExpenses, remainingBalance,
            basicSavings, finalSavings, extraBudget, cancelledTiffins
        )
        val res1 = compareValues(left1, rule.cond1Operator, rule.cond1RightValue)
        return when (rule.logicalOp) {
            ConditionLogicalOp.AND.name -> {
                val left2 = resolveMetricValue(
                    rule.cond2LeftMetric, totalIncome, totalExpenses, remainingBalance,
                    basicSavings, finalSavings, extraBudget, cancelledTiffins
                )
                res1 && compareValues(left2, rule.cond2Operator, rule.cond2RightValue)
            }
            ConditionLogicalOp.OR.name -> {
                val left2 = resolveMetricValue(
                    rule.cond2LeftMetric, totalIncome, totalExpenses, remainingBalance,
                    basicSavings, finalSavings, extraBudget, cancelledTiffins
                )
                res1 || compareValues(left2, rule.cond2Operator, rule.cond2RightValue)
            }
            else -> res1
        }
    }

    private fun applyCustomAction(
        rule: CustomRuleEntity,
        remainingBalance: Double,
        currentSavings: Double,
        currentExtra: Double,
        protectedReserve: Double
    ): Pair<Double, Double> {
        var newSavings = currentSavings
        var newExtra = currentExtra
        val value = rule.actionValue.coerceAtLeast(0.0)

        when (rule.actionOp) {
            RuleActionOp.TRANSFER_EXTRA_TO_SAVINGS.name -> {
                val transferable = (newExtra - protectedReserve).coerceAtLeast(0.0)
                val move = minOf(value, transferable)
                newSavings += move
                newExtra -= move
            }
            RuleActionOp.ADD.name -> {
                if (rule.targetField == RuleTargetField.FINAL_SAVINGS.name || rule.targetField == RuleTargetField.BASIC_SAVINGS.name) {
                    val maxMove = (newExtra - protectedReserve).coerceAtLeast(0.0)
                    val move = minOf(value, maxMove)
                    newSavings += move
                    newExtra -= move
                } else if (rule.targetField == RuleTargetField.EXTRA_BUDGET.name) {
                    val move = minOf(value, newSavings)
                    newExtra += move
                    newSavings -= move
                }
            }
            RuleActionOp.SUBTRACT.name -> {
                if (rule.targetField == RuleTargetField.FINAL_SAVINGS.name || rule.targetField == RuleTargetField.BASIC_SAVINGS.name) {
                    val move = minOf(value, newSavings)
                    newSavings -= move
                    newExtra += move
                } else if (rule.targetField == RuleTargetField.EXTRA_BUDGET.name) {
                    val maxMove = (newExtra - protectedReserve).coerceAtLeast(0.0)
                    val move = minOf(value, maxMove)
                    newExtra -= move
                    newSavings += move
                }
            }
            RuleActionOp.ADD_PERCENT.name -> {
                val pctAmount = roundToNearestMultiple(remainingBalance * (value / 100.0), 1.0)
                if (rule.targetField == RuleTargetField.FINAL_SAVINGS.name || rule.targetField == RuleTargetField.BASIC_SAVINGS.name) {
                    val maxMove = (newExtra - protectedReserve).coerceAtLeast(0.0)
                    val move = minOf(pctAmount, maxMove)
                    newSavings += move
                    newExtra -= move
                }
            }
            RuleActionOp.SUBTRACT_PERCENT.name -> {
                val pctAmount = roundToNearestMultiple(remainingBalance * (value / 100.0), 1.0)
                if (rule.targetField == RuleTargetField.FINAL_SAVINGS.name || rule.targetField == RuleTargetField.BASIC_SAVINGS.name) {
                    val move = minOf(pctAmount, newSavings)
                    newSavings -= move
                    newExtra += move
                }
            }
            RuleActionOp.SET.name -> {
                if (rule.targetField == RuleTargetField.FINAL_SAVINGS.name || rule.targetField == RuleTargetField.BASIC_SAVINGS.name) {
                    val maxAllowed = (remainingBalance - protectedReserve).coerceAtLeast(0.0)
                    newSavings = value.coerceIn(0.0, maxAllowed)
                    newExtra = (remainingBalance - newSavings).coerceAtLeast(0.0)
                }
            }
        }
        return newSavings to newExtra
    }

    /**
     * Generates exact calendar occurrences for an ExpenseDefinition within the financial period of [monthKey].
     * Respects leap years (28/29 Feb), 30/31-day months, start/end dates, and pause state.
     */
    fun generateExpenseOccurrencesForMonth(
        definition: ExpenseDefinitionEntity,
        monthKey: String
    ): List<ExpenseOccurrenceEntity> {
        if (definition.isPaused) return emptyList()
        if (definition.expenseType == ExpenseType.RECURRING.name &&
            com.example.domain.model.ExpenseCategories.isBlockedCanteen(definition.name, definition.category)
        ) {
            return emptyList()
        }
        val (periodStart, periodEnd) = DateUtils.financialPeriodForMonth(monthKey)
        val defStart = DateUtils.parseDisplayOrIso(definition.startDateIso) ?: return emptyList()
        val defEnd = definition.endDateIso?.let { DateUtils.parseDisplayOrIso(it) } ?: LocalDate.MAX

        if (defStart.isAfter(periodEnd) || defEnd.isBefore(periodStart)) return emptyList()

        val effectiveStart = if (defStart.isAfter(periodStart)) defStart else periodStart
        val effectiveEnd = if (defEnd.isBefore(periodEnd)) defEnd else periodEnd
        if (effectiveStart.isAfter(effectiveEnd)) return emptyList()

        val dueDates = mutableListOf<LocalDate>()
        val freq = ExpenseFrequency.entries.firstOrNull { it.name == definition.frequency }
            ?: if (definition.expenseType == ExpenseType.ONE_TIME.name) ExpenseFrequency.ONCE else ExpenseFrequency.MONTHLY_SAME_DAY

        when (freq) {
            ExpenseFrequency.ONCE -> {
                if (!defStart.isBefore(periodStart) && !defStart.isAfter(periodEnd)) {
                    dueDates.add(defStart)
                }
            }
            ExpenseFrequency.DAILY -> {
                var d = effectiveStart
                while (!d.isAfter(effectiveEnd)) {
                    dueDates.add(d)
                    d = d.plusDays(1)
                }
            }
            ExpenseFrequency.EVERY_N_DAYS, ExpenseFrequency.CUSTOM_INTERVAL -> {
                val step = definition.intervalDays.coerceAtLeast(1).toLong()
                var d = defStart
                while (d.isBefore(effectiveStart)) {
                    d = d.plusDays(step)
                }
                while (!d.isAfter(effectiveEnd)) {
                    dueDates.add(d)
                    d = d.plusDays(step)
                }
            }
            ExpenseFrequency.WEEKLY -> {
                var d = defStart
                while (d.isBefore(effectiveStart)) {
                    d = d.plusWeeks(1)
                }
                while (!d.isAfter(effectiveEnd)) {
                    dueDates.add(d)
                    d = d.plusWeeks(1)
                }
            }
            ExpenseFrequency.MONTHLY_ON_DAY -> {
                val ym = DateUtils.parseMonthKey(monthKey)
                val targetDay = definition.dayOfMonth.coerceIn(1, ym.lengthOfMonth())
                val candidate = ym.atDay(targetDay)
                if (!candidate.isBefore(effectiveStart) && !candidate.isAfter(effectiveEnd)) {
                    dueDates.add(candidate)
                }
            }
            ExpenseFrequency.MONTHLY_SAME_DAY -> {
                val ym = DateUtils.parseMonthKey(monthKey)
                val targetDay = defStart.dayOfMonth.coerceIn(1, ym.lengthOfMonth())
                val candidate = ym.atDay(targetDay)
                if (!candidate.isBefore(effectiveStart) && !candidate.isAfter(effectiveEnd)) {
                    dueDates.add(candidate)
                }
            }
        }

        return dueDates.mapIndexed { _, date ->
            val dateIso = DateUtils.toIso(date)
            ExpenseOccurrenceEntity(
                definitionId = definition.id,
                title = definition.name,
                category = definition.category,
                expenseType = definition.expenseType,
                monthKey = monthKey,
                originalMonthKey = monthKey,
                dueDateIso = dateIso,
                amountDue = definition.amount,
                amountPaid = 0.0,
                status = "PENDING",
                isCarriedForward = false,
                notes = definition.notes,
                dedupKey = "exp_${definition.id}_${dateIso}"
            )
        }
    }

    /**
     * Generates income entries for an IncomeSourceEntity for [monthKey] using current ruleSet.
     * Prevents cross-month double counting via deterministic dedupKey.
     */
    fun generateIncomeEntriesForMonth(
        source: IncomeSourceEntity,
        monthKey: String,
        ruleSet: FinancialRuleSetEntity,
        overrideCancelledTiffins: Int? = null
    ): List<IncomeEntryEntity> {
        if (!source.isActive) return emptyList()
        val ym = DateUtils.parseMonthKey(monthKey)
        val (periodStart, periodEnd) = DateUtils.financialPeriodForMonth(monthKey)
        val srcStart = DateUtils.parseDisplayOrIso(source.startDateIso) ?: periodStart
        val srcEnd = source.endDateIso?.let { DateUtils.parseDisplayOrIso(it) } ?: LocalDate.MAX
        if (srcStart.isAfter(periodEnd) || srcEnd.isBefore(periodStart)) return emptyList()

        val freq = IncomeFrequency.entries.firstOrNull { it.name == source.frequency } ?: IncomeFrequency.MONTHLY

        if (source.isTiffinBased || freq == IncomeFrequency.TIFFIN_CYCLE) {
            val totalCancelled = overrideCancelledTiffins ?: ruleSet.defaultMonthlyCancelledTiffins
            val c1 = floor(totalCancelled / 2.0).toInt()
            val c2 = totalCancelled - c1

            val tiffinsPerPayment = ruleSet.maxPayableDaysPerPayment * ruleSet.tiffinsPerDay
            val rawDay1 = if (source.isTiffinBased && source.paymentDay1 != 7 && source.paymentDay2 != 7) {
                source.paymentDay1
            } else {
                ruleSet.paymentDay1
            }
            val rawDay2 = if (source.isTiffinBased && source.paymentDay1 != 7 && source.paymentDay2 != 7) {
                source.paymentDay2
            } else {
                ruleSet.paymentDay2
            }
            val sortedDays = listOf(
                rawDay1.coerceIn(1, ym.lengthOfMonth()),
                rawDay2.coerceIn(1, ym.lengthOfMonth())
            ).sorted()

            // Both recurring payments happen within the current financial month (e.g., 17th & 27th)
            val p1Date = ym.atDay(sortedDays[0])
            val p2Date = ym.atDay(sortedDays[1])

            val amt1 = calculateTiffinIncome(tiffinsPerPayment, c1, ruleSet.tiffinPrice, ruleSet.additionalIncomePerPayment)
            val amt2 = calculateTiffinIncome(tiffinsPerPayment, c2, ruleSet.tiffinPrice, ruleSet.additionalIncomePerPayment)

            return listOf(
                IncomeEntryEntity(
                    sourceId = source.id,
                    sourceName = "${source.name} (Payment 1)",
                    monthKey = monthKey,
                    expectedDateIso = DateUtils.toIso(p1Date),
                    payableTiffins = tiffinsPerPayment,
                    cancelledTiffins = c1,
                    tiffinPrice = ruleSet.tiffinPrice,
                    additionalIncome = ruleSet.additionalIncomePerPayment,
                    expectedAmount = amt1,
                    status = "EXPECTED",
                    notes = "Cycle 1 (${ruleSet.maxPayableDaysPerPayment} days × ${ruleSet.tiffinsPerDay} tiffins • ${sortedDays[0]}th)",
                    dedupKey = "inc_${source.id}_${monthKey}_1"
                ),
                IncomeEntryEntity(
                    sourceId = source.id,
                    sourceName = "${source.name} (Payment 2)",
                    monthKey = monthKey,
                    expectedDateIso = DateUtils.toIso(p2Date),
                    payableTiffins = tiffinsPerPayment,
                    cancelledTiffins = c2,
                    tiffinPrice = ruleSet.tiffinPrice,
                    additionalIncome = ruleSet.additionalIncomePerPayment,
                    expectedAmount = amt2,
                    status = "EXPECTED",
                    notes = "Cycle 2 (${ruleSet.maxPayableDaysPerPayment} days × ${ruleSet.tiffinsPerDay} tiffins • ${sortedDays[1]}th)",
                    dedupKey = "inc_${source.id}_${monthKey}_2"
                )
            )
        }

        val dates = mutableListOf<LocalDate>()
        val effectiveStart = if (srcStart.isAfter(periodStart)) srcStart else periodStart
        val effectiveEnd = if (srcEnd.isBefore(periodEnd)) srcEnd else periodEnd

        when (freq) {
            IncomeFrequency.ONE_TIME -> {
                if (!srcStart.isBefore(periodStart) && !srcStart.isAfter(periodEnd)) dates.add(srcStart)
            }
            IncomeFrequency.DAILY -> {
                var d = effectiveStart
                while (!d.isAfter(effectiveEnd)) {
                    dates.add(d)
                    d = d.plusDays(1)
                }
            }
            IncomeFrequency.WEEKLY -> {
                var d = srcStart
                while (d.isBefore(effectiveStart)) d = d.plusWeeks(1)
                while (!d.isAfter(effectiveEnd)) {
                    dates.add(d)
                    d = d.plusWeeks(1)
                }
            }
            IncomeFrequency.CUSTOM_INTERVAL -> {
                val step = source.intervalDays.coerceAtLeast(1).toLong()
                var d = srcStart
                while (d.isBefore(effectiveStart)) d = d.plusDays(step)
                while (!d.isAfter(effectiveEnd)) {
                    dates.add(d)
                    d = d.plusDays(step)
                }
            }
            IncomeFrequency.MONTHLY, IncomeFrequency.TIFFIN_CYCLE -> {
                val targetDay = source.paymentDay1.coerceIn(1, ym.lengthOfMonth())
                val candidate = ym.atDay(targetDay)
                if (!candidate.isBefore(effectiveStart) && !candidate.isAfter(effectiveEnd)) {
                    dates.add(candidate)
                }
            }
        }

        return dates.map { d ->
            val iso = DateUtils.toIso(d)
            IncomeEntryEntity(
                sourceId = source.id,
                sourceName = source.name,
                monthKey = monthKey,
                expectedDateIso = iso,
                expectedAmount = source.fixedAmount,
                status = "EXPECTED",
                notes = source.notes,
                dedupKey = "inc_${source.id}_${iso}"
            )
        }
    }

    /**
     * Computes Expected Income, Expected Expenses, Current Actual Balance, Projected Future Balance,
     * and Expected Savings without ever counting pending/unpaid expected payments as actual transactions.
     */
    fun calculateExpectedPaymentsSummary(
        expectedPayments: List<ExpectedPaymentEntity>,
        allIncomeEntries: List<IncomeEntryEntity>,
        allExpenseOccurrences: List<ExpenseOccurrenceEntity>,
        allExtraExpenses: List<ExtraExpenseEntity>,
        activeRuleSet: FinancialRuleSetEntity,
        customRules: List<CustomRuleEntity> = emptyList(),
        monthKey: String = "2026-12"
    ): ExpectedPaymentsSummary {
        val activePendingIncome = expectedPayments.filter {
            it.paymentType == ExpectedPaymentType.EXPECTED_INCOME.name &&
                it.status != ExpectedPaymentStatus.COMPLETED.name
        }
        val activePendingExpenses = expectedPayments.filter {
            it.paymentType == ExpectedPaymentType.EXPECTED_EXPENSE.name &&
                it.status != ExpectedPaymentStatus.COMPLETED.name
        }

        val totalExpectedInc = activePendingIncome.sumOf { (it.amount - it.paidAmount).coerceAtLeast(0.0) }
        val totalExpectedExp = activePendingExpenses.sumOf { (it.amount - it.paidAmount).coerceAtLeast(0.0) }

        // Only actual realized receipts & paid expenses count toward Current Actual Balance
        val actualReceivedInc = allIncomeEntries
            .filter { it.status != "CANCELLED" }
            .sumOf { it.actualReceivedAmount ?: 0.0 }

        val actualPaidOccs = allExpenseOccurrences
            .filter { it.status != "CANCELLED" }
            .sumOf { it.amountPaid }
        val actualExtra = allExtraExpenses.sumOf { it.amount }
        val actualPaidExp = actualPaidOccs + actualExtra

        val currentActual = actualReceivedInc - actualPaidExp
        val projectedFuture = currentActual + totalExpectedInc - totalExpectedExp

        val savingsCalc = calculateSavings(
            totalIncome = actualReceivedInc + totalExpectedInc,
            totalExpenses = actualPaidExp + totalExpectedExp,
            ruleSet = activeRuleSet,
            customRules = customRules,
            monthKey = monthKey,
            cancelledTiffins = 0
        )

        return ExpectedPaymentsSummary(
            totalExpectedIncome = totalExpectedInc,
            totalExpectedExpenses = totalExpectedExp,
            actualReceivedIncome = actualReceivedInc,
            actualPaidExpenses = actualPaidExp,
            currentActualBalance = currentActual,
            projectedFutureBalance = projectedFuture,
            expectedSavings = savingsCalc.finalSavings,
            pendingIncomeCount = activePendingIncome.size,
            pendingExpenseCount = activePendingExpenses.size
        )
    }

    fun advanceExpectedDate(
        currentDateIso: String,
        frequency: String,
        customIntervalDays: Int
    ): String {
        val current = DateUtils.parseDisplayOrIso(currentDateIso) ?: LocalDate.now()
        val next = when (ExpectedPaymentFrequency.entries.firstOrNull { it.name == frequency }) {
            ExpectedPaymentFrequency.DAILY -> current.plusDays(1)
            ExpectedPaymentFrequency.WEEKLY -> current.plusWeeks(1)
            ExpectedPaymentFrequency.MONTHLY -> current.plusMonths(1)
            ExpectedPaymentFrequency.CUSTOM -> current.plusDays(customIntervalDays.coerceAtLeast(1).toLong())
            else -> current
        }
        return DateUtils.toIso(next)
    }
}

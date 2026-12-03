package com.example

import com.example.data.local.CustomRuleEntity
import com.example.data.local.ExpenseDefinitionEntity
import com.example.data.local.FinancialRuleSetEntity
import com.example.data.local.IncomeSourceEntity
import com.example.domain.engine.FinancialRuleEngine
import com.example.domain.model.ConditionLogicalOp
import com.example.domain.model.ConditionOperator
import com.example.domain.model.ExpenseCategories
import com.example.domain.model.ExpenseFrequency
import com.example.domain.model.ExpenseType
import com.example.domain.model.IncomeFrequency
import com.example.domain.model.RuleActionOp
import com.example.domain.model.RuleTargetField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinancialCalculationTests {

    private val defaultRules = FinancialRuleSetEntity(
        versionNumber = 1,
        effectiveFromMonth = "2026-12",
        applyScope = "ALL_MONTHS",
        createdAtIso = "2026-12-02"
    )

    @Test
    fun preloaded_december_2026_exact_reproduction() {
        val inc1 = FinancialRuleEngine.calculateTiffinIncome(30, 2, 75.0, 400.0)
        val inc2 = FinancialRuleEngine.calculateTiffinIncome(30, 4, 75.0, 400.0)
        assertEquals(2500.0, inc1, 0.01)
        assertEquals(2350.0, inc2, 0.01)
        val totalIncome = inc1 + inc2
        assertEquals(4850.0, totalIncome, 0.01)

        // Canteen removed from recurring expenses & future budget calculations
        val totalExpenses = 2300.0 + (200.0 * 3) + (75.0 * 3) + 300.0 + 200.0
        assertEquals(3625.0, totalExpenses, 0.01)

        val result = FinancialRuleEngine.calculateSavings(
            totalIncome = totalIncome,
            totalExpenses = totalExpenses,
            ruleSet = defaultRules,
            monthKey = "2026-12",
            cancelledTiffins = 6
        )

        assertEquals(1225.0, result.remainingBalance, 0.01)
        assertEquals(600.0, result.basicSavings, 0.01)
        assertEquals(0.0, result.adjustmentTransferToSavings, 0.01)
        assertEquals(600.0, result.finalSavings, 0.01)
        assertEquals(625.0, result.allocatedExtraBudget, 0.01)
        assertEquals(150.0, result.protectedReserve, 0.01)
        assertEquals(475.0, result.freelySpendableBudget, 0.01)
        assertTrue(result.isConservationSatisfied)
    }

    @Test
    fun preloaded_january_2027_exact_reproduction() {
        val maxBeforeCancel = FinancialRuleEngine.calculateTiffinIncome(60, 0, 75.0, 800.0)
        assertEquals(5300.0, maxBeforeCancel, 0.01)

        val janIncome = FinancialRuleEngine.calculateTiffinIncome(60, 7, 75.0, 800.0)
        assertEquals(4775.0, janIncome, 0.01)

        val janExpenses = 120.0 + 350.0 + (200.0 * 3) + (75.0 * 3) + 300.0 + 200.0
        assertEquals(1795.0, janExpenses, 0.01)

        val result = FinancialRuleEngine.calculateSavings(
            totalIncome = janIncome,
            totalExpenses = janExpenses,
            ruleSet = defaultRules,
            monthKey = "2027-01",
            cancelledTiffins = 7
        )

        assertEquals(2980.0, result.remainingBalance, 0.01)
        assertEquals(1000.0, result.basicSavings, 0.01)
        assertEquals(980.0, result.overflowTransferToSavings, 0.01)
        assertEquals(1980.0, result.finalSavings, 0.01)
        assertEquals(1000.0, result.allocatedExtraBudget, 0.01)
        assertEquals(150.0, result.protectedReserve, 0.01)
        assertEquals(850.0, result.freelySpendableBudget, 0.01)
        assertTrue(result.isConservationSatisfied)
    }

    @Test
    fun rule_2_and_rule_4_target_adjustment_example() {
        // Remaining 844 -> basic 400, extra 444 -> transfers 100 -> final 500, extra 344
        val result = FinancialRuleEngine.calculateSavings(
            totalIncome = 844.0,
            totalExpenses = 0.0,
            ruleSet = defaultRules
        )
        assertEquals(400.0, result.basicSavings, 0.01)
        assertEquals(100.0, result.adjustmentTransferToSavings, 0.01)
        assertEquals(500.0, result.finalSavings, 0.01)
        assertEquals(344.0, result.allocatedExtraBudget, 0.01)
        assertEquals(150.0, result.protectedReserve, 0.01)
        assertEquals(194.0, result.freelySpendableBudget, 0.01)
        assertTrue(result.isConservationSatisfied)
    }

    @Test
    fun rule_5_extra_budget_overflow_example() {
        // Remaining 3385 -> basic capped at 1000, extra 2385 -> overflow 1385 -> final 2385, extra 1000
        val result = FinancialRuleEngine.calculateSavings(
            totalIncome = 3385.0,
            totalExpenses = 0.0,
            ruleSet = defaultRules
        )
        assertEquals(1000.0, result.basicSavings, 0.01)
        assertEquals(1385.0, result.overflowTransferToSavings, 0.01)
        assertEquals(2385.0, result.finalSavings, 0.01)
        assertEquals(1000.0, result.allocatedExtraBudget, 0.01)
        assertTrue(result.isConservationSatisfied)
    }

    @Test
    fun zero_income_and_negative_balance_deficit() {
        val zeroRes = FinancialRuleEngine.calculateSavings(0.0, 0.0, defaultRules)
        assertEquals(0.0, zeroRes.finalSavings, 0.01)
        assertEquals(0.0, zeroRes.allocatedExtraBudget, 0.01)
        assertTrue(zeroRes.insufficientFundsWarning)

        val deficitRes = FinancialRuleEngine.calculateSavings(1000.0, 1450.0, defaultRules)
        assertEquals(450.0, deficitRes.deficitAmount, 0.01)
        assertEquals(0.0, deficitRes.finalSavings, 0.01)
        assertEquals(0.0, deficitRes.allocatedExtraBudget, 0.01)
        assertTrue(deficitRes.insufficientFundsWarning)
    }

    @Test
    fun protected_reserve_never_transferred_to_savings() {
        // Remaining 450 -> basic 200, extra 250 -> needed to reach 500 is 300 (>200 and violates reserve 150)
        val res = FinancialRuleEngine.calculateSavings(450.0, 0.0, defaultRules)
        assertEquals(200.0, res.finalSavings, 0.01)
        assertEquals(250.0, res.allocatedExtraBudget, 0.01)
        assertEquals(150.0, res.protectedReserve, 0.01)
    }

    @Test
    fun calendar_leap_year_and_month_lengths_recurring_expenses() {
        val dailyDef = ExpenseDefinitionEntity(
            id = 1,
            name = "Daily Milk",
            category = "Household",
            amount = 20.0,
            expenseType = ExpenseType.RECURRING.name,
            frequency = ExpenseFrequency.DAILY.name,
            startDateIso = "2026-12-02"
        )
        assertEquals(30, FinancialRuleEngine.generateExpenseOccurrencesForMonth(dailyDef, "2026-12").size)
        assertEquals(31, FinancialRuleEngine.generateExpenseOccurrencesForMonth(dailyDef, "2027-01").size)
        assertEquals(28, FinancialRuleEngine.generateExpenseOccurrencesForMonth(dailyDef, "2027-02").size)
        assertEquals(29, FinancialRuleEngine.generateExpenseOccurrencesForMonth(dailyDef, "2028-02").size)
        assertEquals(30, FinancialRuleEngine.generateExpenseOccurrencesForMonth(dailyDef, "2027-04").size)

        // Canteen is removed from categories and recurring future calculations
        assertFalse(ExpenseCategories.DEFAULT_CATEGORIES.any { it.equals("Canteen", ignoreCase = true) })
        val blockedCanteen = dailyDef.copy(name = "Canteen", category = "Food")
        assertEquals(0, FinancialRuleEngine.generateExpenseOccurrencesForMonth(blockedCanteen, "2027-02").size)

        val oneTimeDef = ExpenseDefinitionEntity(
            id = 2,
            name = "Rasikbhai",
            amount = 2300.0,
            expenseType = ExpenseType.ONE_TIME.name,
            frequency = ExpenseFrequency.ONCE.name,
            startDateIso = "2026-12-18"
        )
        assertEquals(1, FinancialRuleEngine.generateExpenseOccurrencesForMonth(oneTimeDef, "2026-12").size)
        assertEquals(0, FinancialRuleEngine.generateExpenseOccurrencesForMonth(oneTimeDef, "2027-01").size)
    }

    @Test
    fun papa_income_schedule_uses_17th_and_27th_across_all_months_with_unchanged_amounts() {
        val father = IncomeSourceEntity(
            id = 1L,
            name = "Father",
            frequency = IncomeFrequency.TIFFIN_CYCLE.name,
            isTiffinBased = true,
            tiffinsPerDay = 2,
            pricePerTiffin = 75.0,
            maxPayableDaysPerPayment = 15,
            additionalFixedIncomePerPayment = 400.0,
            paymentDay1 = 17,
            paymentDay2 = 27,
            startDateIso = "2026-12-02"
        )

        val decEntries = FinancialRuleEngine.generateIncomeEntriesForMonth(father, "2026-12", defaultRules, overrideCancelledTiffins = 6)
        assertEquals(listOf("2026-12-17", "2026-12-27"), decEntries.map { it.expectedDateIso })
        assertEquals(4850.0, decEntries.sumOf { it.expectedAmount }, 0.01)

        val janEntries = FinancialRuleEngine.generateIncomeEntriesForMonth(father, "2027-01", defaultRules)
        assertEquals(listOf("2027-01-17", "2027-01-27"), janEntries.map { it.expectedDateIso })
        assertEquals(4775.0, janEntries.sumOf { it.expectedAmount }, 0.01)

        val febEntries = FinancialRuleEngine.generateIncomeEntriesForMonth(father, "2027-02", defaultRules)
        assertEquals(listOf("2027-02-17", "2027-02-27"), febEntries.map { it.expectedDateIso })
        assertEquals(4775.0, febEntries.sumOf { it.expectedAmount }, 0.01)
    }

    @Test
    fun custom_if_and_or_then_rules_and_validation() {
        val invalidRule = defaultRules.copy(savingsRoundingMultiple = 0.0, minBasicSavings = 900.0, maxBasicSavings = 500.0)
        val validation = FinancialRuleEngine.validateRuleSet(invalidRule)
        assertFalse(validation.isValid)
        assertTrue(validation.errors.size >= 2)

        val customRule = CustomRuleEntity(
            id = 1,
            name = "Bonus Savings on Low Cancellations",
            cond1LeftMetric = "REMAINING_BALANCE",
            cond1Operator = ConditionOperator.GT.name,
            cond1RightValue = 2000.0,
            logicalOp = ConditionLogicalOp.AND.name,
            cond2LeftMetric = "CANCELLED_TIFFINS",
            cond2Operator = ConditionOperator.LTE.name,
            cond2RightValue = 7.0,
            targetField = RuleTargetField.FINAL_SAVINGS.name,
            actionOp = RuleActionOp.TRANSFER_EXTRA_TO_SAVINGS.name,
            actionValue = 200.0
        )
        val res = FinancialRuleEngine.calculateSavings(
            totalIncome = 4775.0,
            totalExpenses = 2415.0,
            ruleSet = defaultRules,
            customRules = listOf(customRule),
            monthKey = "2027-01",
            cancelledTiffins = 7
        )
        assertEquals(1560.0, res.finalSavings, 0.01)
        assertEquals(800.0, res.allocatedExtraBudget, 0.01)
        assertTrue(res.isConservationSatisfied)
    }
}

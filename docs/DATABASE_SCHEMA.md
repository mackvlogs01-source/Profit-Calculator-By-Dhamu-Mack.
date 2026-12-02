# Dhamu Budget – Database Schema (`dhamu_budget.db`)

Room Database Version: `1` (`com.example.data.local.DhamuDatabase`, `exportSchema = true`)

## Tables

1. **`rule_sets`** (`FinancialRuleSetEntity`)
   - Stores versioned snapshots of all 15 editable calculation rules (`tiffinPrice`, `tiffinsPerDay`, `maxPayableDaysPerPayment`, `additionalIncomePerPayment`, `paymentDay1`, `paymentDay2`, `defaultMonthlyCancelledTiffins`, `savingsPercentage`, `minBasicSavings`, `maxBasicSavings`, `savingsRoundingMultiple`, `savingsTargetMultiple`, `maxAdjustmentTransfer`, `protectedReserve`, `maxExtraExpenseBudget`), rule enable flags, `executionOrderCsv`, `effectiveFromMonth`, `applyScope`, and `versionNumber`.

2. **`custom_rules`** (`CustomRuleEntity`)
   - Stores user-defined `IF / AND / OR / THEN` conditional rules (`cond1LeftMetric`, `cond1Operator`, `cond1RightValue`, `logicalOp`, `cond2LeftMetric`, `cond2Operator`, `cond2RightValue`, `targetField`, `actionOp`, `actionValue`, `priorityOrder`, `enabled`).

3. **`income_sources`** (`IncomeSourceEntity`)
   - Stores income templates (e.g., `Father` tiffin cycle plus unlimited daily, weekly, monthly, custom interval, or one-time sources) with `startDateIso` and optional `endDateIso`.

4. **`income_entries`** (`IncomeEntryEntity`)
   - Stores monthly attributed income records with unique index on `dedupKey` preventing duplicate entries across financial months (`monthKey` vs `expectedDateIso`), `expectedAmount`, `actualReceivedAmount`, `isOverride`, and `status`.

5. **`cancelled_tiffin_logs`** (`CancelledTiffinLogEntity`)
   - Date-specific cancelled tiffin records (`sourceId`, `monthKey`, `dateIso`, `cancelledCount`, `note`).

6. **`expense_definitions`** (`ExpenseDefinitionEntity`)
   - Type A (`ONE_TIME`) and Type B (`RECURRING`) expense templates with `frequency`, `intervalDays`, `dayOfMonth`, `startDateIso`, `endDateIso`, and `isPaused`.

7. **`expense_occurrences`** (`ExpenseOccurrenceEntity`)
   - Individual scheduled/paid/partial/overdue/cancelled expense items with unique index on `dedupKey` and `originalMonthKey` + `isCarriedForward` to carry unpaid expenses forward without double counting.

8. **`extra_expenses`** (`ExtraExpenseEntity`)
   - Actual recorded extra expenses (`monthKey`, `title`, `amount`, `dateIso`, `category`, `notes`) kept strictly separate from allocated extra budget.

9. **`extra_budget_actions`** (`ExtraBudgetActionEntity`)
   - Manual actions on unused extra budget (`TRANSFER_TO_SAVINGS`, `CARRY_FORWARD_NEXT_MONTH`).

10. **`monthly_snapshots`** (`MonthlySnapshotEntity`)
    - Unique per `monthKey` (`YYYY-MM`); caches computed monthly totals, savings breakdown, extra budget allocation, `appliedRuleVersion`, and `isLocked` flag preserving historical reports.

11. **`notification_configs`** (`NotificationConfigEntity`)
    - Stores the 7 offline reminder configurations (`typeId`, `enabled`, `hour`, `minute`, `daysBefore`).

12. **`wallet_balances`** (`WalletBalanceEntity`)
    - Tracks the separate cash-in-hand opening balance (`₹400` default) distinct from monthly budget allocations.

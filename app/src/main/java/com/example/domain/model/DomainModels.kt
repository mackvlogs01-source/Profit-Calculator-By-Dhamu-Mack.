package com.example.domain.model

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class AppLanguage(val code: String, val displayName: String) {
    GUJARATI("gu", "ગુજરાતી"),
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी")
}

enum class ThemeMode(val code: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark")
}

enum class IncomeFrequency {
    TIFFIN_CYCLE,
    DAILY,
    WEEKLY,
    MONTHLY,
    CUSTOM_INTERVAL,
    ONE_TIME
}

enum class IncomeStatus {
    EXPECTED,
    RECEIVED,
    PARTIAL,
    CANCELLED
}

enum class ExpenseType {
    ONE_TIME,
    RECURRING
}

enum class ExpenseFrequency {
    ONCE,
    DAILY,
    EVERY_N_DAYS,
    WEEKLY,
    MONTHLY_ON_DAY,
    MONTHLY_SAME_DAY,
    CUSTOM_INTERVAL
}

enum class ExpenseStatus {
    PENDING,
    PAID,
    PARTIAL,
    OVERDUE,
    CANCELLED
}

enum class RuleScope {
    SELECTED_MONTH,
    FUTURE_MONTHS,
    ALL_MONTHS
}

enum class RuleStepType(val id: String) {
    BASIC_SAVINGS("BASIC_SAVINGS"),
    SAVINGS_LIMITS("SAVINGS_LIMITS"),
    TARGET_ADJUSTMENT("TARGET_ADJUSTMENT"),
    EXTRA_BUDGET_OVERFLOW("EXTRA_BUDGET_OVERFLOW"),
    CUSTOM_RULES("CUSTOM_RULES")
}

enum class ConditionLogicalOp {
    NONE,
    AND,
    OR
}

enum class ConditionOperator(val symbol: String) {
    GT(">"),
    GTE(">="),
    LT("<"),
    LTE("<="),
    EQ("=="),
    NEQ("!=")
}

enum class RuleTargetField {
    FINAL_SAVINGS,
    EXTRA_BUDGET,
    BASIC_SAVINGS,
    TOTAL_INCOME,
    TOTAL_EXPENSES
}

enum class RuleActionOp(val symbol: String) {
    ADD("+"),
    SUBTRACT("-"),
    ADD_PERCENT("+%"),
    SUBTRACT_PERCENT("-%"),
    SET("="),
    TRANSFER_EXTRA_TO_SAVINGS("EXTRA->SAVINGS")
}

enum class NotificationType(val id: String) {
    UPCOMING_INCOME("upcoming_income"),
    UPCOMING_EXPENSE("upcoming_expense"),
    OVERDUE_PAYMENT("overdue_payment"),
    RECURRING_EXPENSE("recurring_expense"),
    MONTHLY_REPORT("monthly_report"),
    SAVINGS_MILESTONE("savings_milestone"),
    EXTRA_BUDGET_LIMIT("extra_budget_limit")
}

object DateUtils {
    val DISPLAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ENGLISH)
    val ISO_FORMAT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    val MONTH_KEY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.ENGLISH)

    fun formatDisplay(isoDate: String): String {
        return runCatching {
            LocalDate.parse(isoDate, ISO_FORMAT).format(DISPLAY_FORMAT)
        }.getOrElse { isoDate }
    }

    fun formatDisplay(date: LocalDate): String = date.format(DISPLAY_FORMAT)

    fun parseDisplayOrIso(text: String): LocalDate? {
        val trimmed = text.trim()
        return runCatching { LocalDate.parse(trimmed, DISPLAY_FORMAT) }.getOrNull()
            ?: runCatching { LocalDate.parse(trimmed, ISO_FORMAT) }.getOrNull()
    }

    fun toIso(date: LocalDate): String = date.format(ISO_FORMAT)

    fun monthKey(yearMonth: YearMonth): String = yearMonth.format(MONTH_KEY_FORMAT)

    fun parseMonthKey(monthKey: String): YearMonth {
        return runCatching { YearMonth.parse(monthKey, MONTH_KEY_FORMAT) }
            .getOrElse { YearMonth.of(2026, 12) }
    }

    fun formatMonthTitle(monthKey: String, language: AppLanguage): String {
        val ym = parseMonthKey(monthKey)
        val monthNamesGu = listOf(
            "જાન્યુઆરી", "ફેબ્રુઆરી", "માર્ચ", "એપ્રિલ", "મે", "જૂન",
            "જુલાઈ", "ઓગસ્ટ", "સપ્ટેમ્બર", "ઓક્ટોબર", "નવેમ્બર", "ડિસેમ્બર"
        )
        val monthNamesHi = listOf(
            "जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून",
            "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर", "दिसंबर"
        )
        val monthNamesEn = listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )
        val idx = (ym.monthValue - 1).coerceIn(0, 11)
        return when (language) {
            AppLanguage.GUJARATI -> "${monthNamesGu[idx]} ${ym.year}"
            AppLanguage.HINDI -> "${monthNamesHi[idx]} ${ym.year}"
            AppLanguage.ENGLISH -> "${monthNamesEn[idx]} ${ym.year}"
        }
    }

    fun financialPeriodForMonth(monthKey: String): Pair<LocalDate, LocalDate> {
        val ym = parseMonthKey(monthKey)
        val start = if (ym.year == 2026 && ym.monthValue == 12) {
            LocalDate.of(2026, 12, 2)
        } else {
            ym.atDay(1)
        }
        val end = ym.atEndOfMonth()
        return start to end
    }
}

object CurrencyUtils {
    fun formatRupees(amount: Double, showDecimals: Boolean = false): String {
        val negative = amount < -0.005
        val absVal = kotlin.math.abs(amount)
        val formatted = if (!showDecimals && kotlin.math.abs(absVal - kotlin.math.round(absVal)) < 0.01) {
            formatIndianInteger(kotlin.math.round(absVal).toLong())
        } else {
            val whole = absVal.toLong()
            val dec = kotlin.math.round((absVal - whole) * 100).toInt().coerceIn(0, 99)
            if (dec == 0 && !showDecimals) formatIndianInteger(whole)
            else "${formatIndianInteger(whole)}.${dec.toString().padStart(2, '0')}"
        }
        return if (negative) "-₹$formatted" else "₹$formatted"
    }

    fun formatIndianInteger(value: Long): String {
        val s = value.toString()
        if (s.length <= 3) return s
        val lastThree = s.takeLast(3)
        val rest = s.dropLast(3)
        val sb = StringBuilder()
        var i = rest.length
        var count = 0
        while (i > 0) {
            i--
            sb.append(rest[i])
            count++
            if (count == 2 && i > 0) {
                sb.append(',')
                count = 0
            }
        }
        return sb.reverse().toString() + "," + lastThree
    }
}

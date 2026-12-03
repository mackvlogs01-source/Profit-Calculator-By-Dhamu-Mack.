package com.example.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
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

object ExpenseCategories {
    val DEFAULT_CATEGORIES = listOf(
        "General",
        "Personal",
        "Household",
        "Subscription / Dues",
        "Study / Work",
        "Transport",
        "Bills",
        "Health",
        "Other"
    )

    fun isBlockedCanteen(name: String, category: String): Boolean {
        val cleanName = name.trim().lowercase()
        val cleanCat = category.trim().lowercase()
        return cleanName == "canteen" || cleanCat == "canteen"
    }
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

enum class ExpectedPaymentType {
    EXPECTED_INCOME,
    EXPECTED_EXPENSE
}

enum class ExpectedPaymentFrequency {
    ONE_TIME,
    DAILY,
    WEEKLY,
    MONTHLY,
    CUSTOM
}

enum class ExpectedPaymentStatus {
    PENDING,
    PARTIAL,
    COMPLETED
}

enum class DueDateUrgency {
    PAID,
    PARTIAL,
    UPCOMING,
    DUE_SOON,
    DUE_TODAY,
    OVERDUE,
    CANCELLED
}

data class DueDateStatus(
    val urgency: DueDateUrgency,
    val remainingDays: Long?,
    val targetDate: LocalDate?
)

object IstClockUtils {
    val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
    private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("hh:mm:ss a", Locale.ENGLISH)

    fun nowIst(): ZonedDateTime = ZonedDateTime.now(IST_ZONE)

    fun todayIst(): LocalDate = nowIst().toLocalDate()

    fun formatWeekday(dayOfWeek: DayOfWeek, language: AppLanguage): String = when (language) {
        AppLanguage.GUJARATI -> when (dayOfWeek) {
            DayOfWeek.MONDAY -> "સોમવાર"
            DayOfWeek.TUESDAY -> "મંગળવાર"
            DayOfWeek.WEDNESDAY -> "બુધવાર"
            DayOfWeek.THURSDAY -> "ગુરુવાર"
            DayOfWeek.FRIDAY -> "શુક્રવાર"
            DayOfWeek.SATURDAY -> "શનિવાર"
            DayOfWeek.SUNDAY -> "રવિવાર"
        }
        AppLanguage.HINDI -> when (dayOfWeek) {
            DayOfWeek.MONDAY -> "सोमवार"
            DayOfWeek.TUESDAY -> "मंगलवार"
            DayOfWeek.WEDNESDAY -> "बुधवार"
            DayOfWeek.THURSDAY -> "गुरुवार"
            DayOfWeek.FRIDAY -> "शुक्रवार"
            DayOfWeek.SATURDAY -> "शनिवार"
            DayOfWeek.SUNDAY -> "रविवार"
        }
        AppLanguage.ENGLISH -> when (dayOfWeek) {
            DayOfWeek.MONDAY -> "Monday"
            DayOfWeek.TUESDAY -> "Tuesday"
            DayOfWeek.WEDNESDAY -> "Wednesday"
            DayOfWeek.THURSDAY -> "Thursday"
            DayOfWeek.FRIDAY -> "Friday"
            DayOfWeek.SATURDAY -> "Saturday"
            DayOfWeek.SUNDAY -> "Sunday"
        }
    }

    fun formatMonthName(monthValue: Int, language: AppLanguage): String {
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
        val idx = (monthValue - 1).coerceIn(0, 11)
        return when (language) {
            AppLanguage.GUJARATI -> monthNamesGu[idx]
            AppLanguage.HINDI -> monthNamesHi[idx]
            AppLanguage.ENGLISH -> monthNamesEn[idx]
        }
    }

    fun formatDateWithMonthAndYear(date: LocalDate, language: AppLanguage): String {
        val day = date.dayOfMonth.toString().padStart(2, '0')
        val monthName = formatMonthName(date.monthValue, language)
        return "$day $monthName ${date.year}"
    }

    fun formatLiveTime(zdt: ZonedDateTime): String {
        return "${zdt.withZoneSameInstant(IST_ZONE).format(TIME_FORMAT)} IST"
    }
}

object DueDateTracker {
    fun evaluate(
        targetDateIso: String?,
        isPaidOrReceived: Boolean,
        isCancelled: Boolean = false,
        explicitOverdue: Boolean = false,
        isPartial: Boolean = false,
        todayIst: LocalDate = IstClockUtils.todayIst()
    ): DueDateStatus {
        val parsed = targetDateIso?.let { DateUtils.parseDisplayOrIso(it) }
        val days = parsed?.let { ChronoUnit.DAYS.between(todayIst, it) }
        if (isCancelled) {
            return DueDateStatus(DueDateUrgency.CANCELLED, days, parsed)
        }
        if (isPaidOrReceived) {
            return DueDateStatus(DueDateUrgency.PAID, days, parsed)
        }
        if (isPartial) {
            return DueDateStatus(DueDateUrgency.PARTIAL, days, parsed)
        }
        if (parsed == null) {
            val urgency = if (explicitOverdue) DueDateUrgency.OVERDUE else DueDateUrgency.UPCOMING
            return DueDateStatus(urgency, null, null)
        }
        val urgency = when {
            days!! < 0L -> DueDateUrgency.OVERDUE
            days == 0L -> DueDateUrgency.DUE_TODAY
            days in 1L..3L -> DueDateUrgency.DUE_SOON
            else -> DueDateUrgency.UPCOMING
        }
        return DueDateStatus(urgency, days, parsed)
    }

    fun formatBadgeLabel(
        status: DueDateStatus,
        language: AppLanguage,
        isIncome: Boolean = false,
        useCompletedLabel: Boolean = false
    ): String {
        val days = status.remainingDays
        return when (status.urgency) {
            DueDateUrgency.PAID -> when (language) {
                AppLanguage.GUJARATI -> if (useCompletedLabel) "પૂર્ણ" else if (isIncome) "મળેલ" else "ચૂકવેલ"
                AppLanguage.HINDI -> if (useCompletedLabel) "पूर्ण" else if (isIncome) "प्राप्त" else "भुगतान किया"
                AppLanguage.ENGLISH -> if (useCompletedLabel) "Completed" else if (isIncome) "Received" else "Paid"
            }
            DueDateUrgency.PARTIAL -> {
                val suffix = when {
                    days == null -> ""
                    days < 0L -> " (${kotlin.math.abs(days)}d)"
                    days == 0L -> " • ${when (language) { AppLanguage.GUJARATI -> "આજે"; AppLanguage.HINDI -> "आज"; AppLanguage.ENGLISH -> "Today" }}"
                    else -> " • ${days}d"
                }
                val base = when (language) {
                    AppLanguage.GUJARATI -> "આંશિક ચૂકવેલ"
                    AppLanguage.HINDI -> "आंशिक भुगतान"
                    AppLanguage.ENGLISH -> "Partially Paid"
                }
                "$base$suffix"
            }
            DueDateUrgency.CANCELLED -> when (language) {
                AppLanguage.GUJARATI -> "રદ"
                AppLanguage.HINDI -> "रद्द"
                AppLanguage.ENGLISH -> "Cancelled"
            }
            DueDateUrgency.OVERDUE -> {
                val overdueDays = kotlin.math.abs(days ?: 1L).coerceAtLeast(1L)
                when (language) {
                    AppLanguage.GUJARATI -> "$overdueDays દિવસ મુદત વીતી"
                    AppLanguage.HINDI -> "$overdueDays दिन अतिदेय"
                    AppLanguage.ENGLISH -> "Overdue by $overdueDays ${if (overdueDays == 1L) "day" else "days"}"
                }
            }
            DueDateUrgency.DUE_TODAY -> when (language) {
                AppLanguage.GUJARATI -> "આજે બાકી"
                AppLanguage.HINDI -> "आज देय"
                AppLanguage.ENGLISH -> "Due Today"
            }
            DueDateUrgency.DUE_SOON -> {
                val d = (days ?: 1L).coerceAtLeast(1L)
                when (language) {
                    AppLanguage.GUJARATI -> "$d દિવસમાં બાકી"
                    AppLanguage.HINDI -> "$d दिन में देय"
                    AppLanguage.ENGLISH -> "Due in $d ${if (d == 1L) "day" else "days"}"
                }
            }
            DueDateUrgency.UPCOMING -> {
                if (days != null) {
                    when (language) {
                        AppLanguage.GUJARATI -> "$days દિવસ બાકી"
                        AppLanguage.HINDI -> "$days दिन शेष"
                        AppLanguage.ENGLISH -> "Upcoming • $days days"
                    }
                } else {
                    when (language) {
                        AppLanguage.GUJARATI -> "આગામી"
                        AppLanguage.HINDI -> "आगामी"
                        AppLanguage.ENGLISH -> "Upcoming"
                    }
                }
            }
        }
    }
}

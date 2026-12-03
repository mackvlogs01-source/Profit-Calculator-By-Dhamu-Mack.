package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.domain.model.AppLanguage
import com.example.domain.model.ThemeMode

@Immutable
data class FinanceSectionColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val savings: Color,
    val savingsContainer: Color,
    val extra: Color,
    val extraContainer: Color,
    val dueUpcoming: Color,
    val dueUpcomingContainer: Color,
    val dueSoon: Color,
    val dueSoonContainer: Color,
    val dueToday: Color,
    val dueTodayContainer: Color,
    val dueOverdue: Color,
    val dueOverdueContainer: Color,
    val duePartial: Color,
    val duePartialContainer: Color,
    val isDark: Boolean
)

val LocalFinanceColors = staticCompositionLocalOf {
    FinanceSectionColors(
        income = IncomeLight,
        incomeContainer = IncomeContainerLight,
        expense = ExpenseLight,
        expenseContainer = ExpenseContainerLight,
        savings = SavingsLight,
        savingsContainer = SavingsContainerLight,
        extra = ExtraLight,
        extraContainer = ExtraContainerLight,
        dueUpcoming = DueUpcomingLight,
        dueUpcomingContainer = DueUpcomingContainerLight,
        dueSoon = DueSoonOrangeLight,
        dueSoonContainer = DueSoonOrangeContainerLight,
        dueToday = DueTodayRedLight,
        dueTodayContainer = DueTodayRedContainerLight,
        dueOverdue = OverdueDarkRedLight,
        dueOverdueContainer = OverdueDarkRedContainerLight,
        duePartial = DuePartialTealLight,
        duePartialContainer = DuePartialTealContainerLight,
        isDark = false
    )
}

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    error = ExpenseLight
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    error = ExpenseDark
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun DhamuBudgetTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    language: AppLanguage = AppLanguage.GUJARATI,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
    val sectionColors = if (isDark) {
        FinanceSectionColors(
            income = IncomeDark,
            incomeContainer = IncomeContainerDark,
            expense = ExpenseDark,
            expenseContainer = ExpenseContainerDark,
            savings = SavingsDark,
            savingsContainer = SavingsContainerDark,
            extra = ExtraDark,
            extraContainer = ExtraContainerDark,
            dueUpcoming = DueUpcomingDark,
            dueUpcomingContainer = DueUpcomingContainerDark,
            dueSoon = DueSoonOrangeDark,
            dueSoonContainer = DueSoonOrangeContainerDark,
            dueToday = DueTodayRedDark,
            dueTodayContainer = DueTodayRedContainerDark,
            dueOverdue = OverdueDarkRedDark,
            dueOverdueContainer = OverdueDarkRedContainerDark,
            duePartial = DuePartialTealDark,
            duePartialContainer = DuePartialTealContainerDark,
            isDark = true
        )
    } else {
        FinanceSectionColors(
            income = IncomeLight,
            incomeContainer = IncomeContainerLight,
            expense = ExpenseLight,
            expenseContainer = ExpenseContainerLight,
            savings = SavingsLight,
            savingsContainer = SavingsContainerLight,
            extra = ExtraLight,
            extraContainer = ExtraContainerLight,
            dueUpcoming = DueUpcomingLight,
            dueUpcomingContainer = DueUpcomingContainerLight,
            dueSoon = DueSoonOrangeLight,
            dueSoonContainer = DueSoonOrangeContainerLight,
            dueToday = DueTodayRedLight,
            dueTodayContainer = DueTodayRedContainerLight,
            dueOverdue = OverdueDarkRedLight,
            dueOverdueContainer = OverdueDarkRedContainerLight,
            duePartial = DuePartialTealLight,
            duePartialContainer = DuePartialTealContainerLight,
            isDark = false
        )
    }

    val typography = androidx.compose.runtime.remember(language) { buildAppTypography(language) }

    CompositionLocalProvider(LocalFinanceColors provides sectionColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = AppShapes,
            content = content
        )
    }
}

package com.example

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DatabaseSeeder
import com.example.data.local.DhamuDatabase
import com.example.data.repository.FinanceRepository
import com.example.domain.model.AppLanguage
import com.example.domain.model.DueDateTracker
import com.example.domain.model.DueDateUrgency
import com.example.domain.model.IstClockUtils
import com.example.service.CrashLogger
import com.example.service.ReminderNotifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class RuntimeStabilityRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun concurrent_seeding_is_atomic_and_prevents_duplicates_on_api29() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, DhamuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = FinanceRepository(db)
            val jobs = (1..10).map {
                async(Dispatchers.IO) {
                    DatabaseSeeder.seedInitialDataIfEmpty(db)
                    repo.ensureAndRecalculateMonth("2026-12")
                    repo.ensureAndRecalculateMonth("2027-01")
                }
            }
            jobs.awaitAll()

            assertEquals(1, db.ruleSetDao().getAllRuleSets().size)
            assertEquals(1, db.incomeDao().getSources().size)
            assertEquals(4, db.incomeDao().getAllEntries().size)
            assertEquals(8, db.expenseDao().getDefinitions().size)

            val decSnap = db.snapshotDao().getSnapshot("2026-12")!!
            val janSnap = db.snapshotDao().getSnapshot("2027-01")!!
            assertEquals(4850.0, decSnap.expectedIncome, 0.01)
            assertEquals(4225.0, decSnap.totalExpenses, 0.01)
            assertEquals(300.0, decSnap.finalSavings, 0.01)
            assertEquals(325.0, decSnap.allocatedExtraBudget, 0.01)

            assertEquals(4775.0, janSnap.expectedIncome, 0.01)
            assertEquals(2415.0, janSnap.totalExpenses, 0.01)
            assertEquals(1360.0, janSnap.finalSavings, 0.01)
            assertEquals(1000.0, janSnap.allocatedExtraBudget, 0.01)
        } finally {
            db.close()
        }
    }

    @Test
    fun notification_uses_monochrome_vector_icon_not_adaptive_launcher_on_api29() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(Build.VERSION_CODES.Q, Build.VERSION.SDK_INT)

        ReminderNotifier.showNotification(
            context = context,
            id = 9001,
            title = "API 29 Stability Check",
            message = "Notification small icon validation"
        )

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(nm)
        val posted = shadowNm.getNotification(9001)
        assertNotNull("Expected notification to be posted safely on API 29", posted)
        assertEquals(R.drawable.ic_stat_dhamu, posted!!.smallIcon.resId)
        assertNotEquals(R.mipmap.ic_launcher, posted.smallIcon.resId)
    }

    @Test
    fun crash_logger_records_and_clears_errors_cleanly() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        CrashLogger.clearLogs(context)
        CrashLogger.recordError(
            context = context,
            tag = "StabilityAudit",
            message = "Test non-fatal audit entry",
            throwable = IllegalStateException("Synthetic check")
        )
        val logs = CrashLogger.readLogs(context)
        assertTrue(logs.contains("StabilityAudit"))
        assertTrue(logs.contains("Synthetic check"))

        CrashLogger.clearLogs(context)
        assertFalse(CrashLogger.readLogs(context).contains("StabilityAudit"))
    }

    @Test
    fun ist_clock_midnight_rollover_and_due_date_tracking_work_across_languages() {
        val beforeMidnight = ZonedDateTime.of(2026, 12, 17, 23, 59, 59, 0, IstClockUtils.IST_ZONE)
        val afterMidnight = beforeMidnight.plusSeconds(2)

        assertEquals(LocalDate.of(2026, 12, 17), beforeMidnight.toLocalDate())
        assertEquals(LocalDate.of(2026, 12, 18), afterMidnight.toLocalDate())
        assertTrue(IstClockUtils.formatLiveTime(afterMidnight).endsWith("IST"))
        assertEquals("શુક્રવાર", IstClockUtils.formatWeekday(afterMidnight.dayOfWeek, AppLanguage.GUJARATI))
        assertEquals("शुक्रवार", IstClockUtils.formatWeekday(afterMidnight.dayOfWeek, AppLanguage.HINDI))
        assertEquals("Friday", IstClockUtils.formatWeekday(afterMidnight.dayOfWeek, AppLanguage.ENGLISH))

        val paid = DueDateTracker.evaluate("2026-12-18", isPaidOrReceived = true, todayIst = LocalDate.of(2026, 12, 18))
        assertEquals(DueDateUrgency.PAID, paid.urgency)

        val upcoming = DueDateTracker.evaluate("2026-12-25", isPaidOrReceived = false, todayIst = LocalDate.of(2026, 12, 17))
        assertEquals(DueDateUrgency.UPCOMING, upcoming.urgency)
        assertEquals(8L, upcoming.remainingDays)

        val dueSoon = DueDateTracker.evaluate("2026-12-18", isPaidOrReceived = false, todayIst = LocalDate.of(2026, 12, 16))
        assertEquals(DueDateUrgency.DUE_SOON, dueSoon.urgency)
        assertEquals(2L, dueSoon.remainingDays)

        val dueToday = DueDateTracker.evaluate("2026-12-18", isPaidOrReceived = false, todayIst = afterMidnight.toLocalDate())
        assertEquals(DueDateUrgency.DUE_TODAY, dueToday.urgency)
        assertEquals(0L, dueToday.remainingDays)

        val overdue = DueDateTracker.evaluate("2026-12-18", isPaidOrReceived = false, todayIst = LocalDate.of(2026, 12, 19))
        assertEquals(DueDateUrgency.OVERDUE, overdue.urgency)
        assertEquals(-1L, overdue.remainingDays)
    }

    @Test
    fun main_activity_renders_dashboard_ist_clock_profile_and_navigates_on_api29() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_owner_name", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextContains("Machhi Dharmendrakumar Shankarbhai")
        composeRule.onNodeWithTag("dashboard_ist_clock_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_ist_time_text").assertTextContains("IST", substring = true)

        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_income_card"))
        composeRule.onNodeWithTag("dashboard_income_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_expense_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_savings_card"))
        composeRule.onNodeWithTag("dashboard_savings_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_extra_card").assertIsDisplayed()

        // Open Profile page from Dashboard banner
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_profile_chip"))
        composeRule.onNodeWithTag("dashboard_profile_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_full_name")
            .assertIsDisplayed()
            .assertTextContains("Machhi Dharmendrakumar Shankarbhai")
        composeRule.onNodeWithTag("top_back_button").performClick()
        composeRule.waitForIdle()

        // Navigate through all top-level tabs cleanly on API 29
        composeRule.onNodeWithTag("nav_income").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_income_fab").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_expenses").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_expense_fab").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_rules").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_more").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_dashboard").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_income_card"))
        composeRule.onNodeWithTag("dashboard_income_card").assertIsDisplayed()
    }
}

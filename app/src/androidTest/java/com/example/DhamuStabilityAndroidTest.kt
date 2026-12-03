package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.service.CrashLogger
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DhamuStabilityAndroidTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun endToEnd_navigation_db_mutations_and_recreate_stay_stable() {
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        CrashLogger.clearLogs(targetContext)

        // Wait for initial seed & dashboard load
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithTag("dashboard_list").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("dashboard_owner_name", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextContains("Machhi Dharmendrakumar Shankarbhai")
        composeRule.onNodeWithTag("dashboard_ist_clock_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_income_card"))
        composeRule.onNodeWithTag("dashboard_income_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_expense_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_savings_card"))
        composeRule.onNodeWithTag("dashboard_savings_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_extra_card").assertIsDisplayed()

        // Visit Profile screen from Dashboard
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_profile_chip"))
        composeRule.onNodeWithTag("dashboard_profile_chip").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("profile_full_name").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("profile_full_name")
            .assertIsDisplayed()
            .assertTextContains("Machhi Dharmendrakumar Shankarbhai")
        composeRule.onNodeWithTag("top_back_button").performClick()
        composeRule.waitForIdle()

        // Navigate to Income tab and perform a DB write then revert it
        composeRule.onNodeWithTag("nav_income").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("decrement_cancelled_tiffin").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("decrement_cancelled_tiffin").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("increment_cancelled_tiffin").performClick()
        composeRule.waitForIdle()

        // Navigate to Expenses tab
        composeRule.onNodeWithTag("nav_expenses").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("add_expense_fab").fetchSemanticsNodes().isNotEmpty()
        }

        // Navigate to Rules & More Hub
        composeRule.onNodeWithTag("nav_rules").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_more").performClick()
        composeRule.waitForIdle()

        // Return to Dashboard and recreate Activity to verify lifecycle & DB reattach safety
        composeRule.onNodeWithTag("nav_dashboard").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_add_expected_payment_button"))
        composeRule.onNodeWithTag("dashboard_add_expected_payment_button").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_balances_card"))
        composeRule.onNodeWithTag("dashboard_balances_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_manage_expected_button"))
        composeRule.onNodeWithTag("dashboard_manage_expected_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("add_expected_payment_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("top_back_button").performClick()
        composeRule.waitForIdle()

        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithTag("dashboard_income_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("dashboard_income_card").assertIsDisplayed()

        // Switch months back and forth to verify reactive SQLite queries
        composeRule.onNodeWithTag("next_month_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("prev_month_button").performClick()
        composeRule.waitForIdle()

        // Ensure no fatal crash was captured by CrashLogger
        val logs = CrashLogger.readLogs(targetContext)
        assertTrue("Unexpected fatal error recorded: $logs", !logs.contains("[FATAL]"))
    }
}

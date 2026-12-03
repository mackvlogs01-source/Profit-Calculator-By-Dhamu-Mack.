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
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class RuntimeStabilityRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun main_activity_renders_dashboard_ist_clock_profile_and_navigates_on_api29() {
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithTag("dashboard_list").fetchSemanticsNodes().isNotEmpty()
        }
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
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_add_expected_payment_button"))
        composeRule.onNodeWithTag("dashboard_add_expected_payment_button").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_balances_card"))
        composeRule.onNodeWithTag("dashboard_balances_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_expected_income_section"))
        composeRule.onNodeWithTag("dashboard_expected_income_section").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_expected_expense_section"))
        composeRule.onNodeWithTag("dashboard_expected_expense_section").assertIsDisplayed()

        // Navigate to Expected Payments screen and add an expected payment via UI
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_manage_expected_button"))
        composeRule.onNodeWithTag("dashboard_manage_expected_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_expected_payment_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ep_name_input").performTextInput("Kiran Bhai")
        composeRule.onNodeWithTag("ep_amount_input").performTextInput("1500")
        composeRule.onNodeWithTag("ep_save_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_back_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_income_card"))
        composeRule.onNodeWithTag("dashboard_income_card").assertIsDisplayed()
    }
}

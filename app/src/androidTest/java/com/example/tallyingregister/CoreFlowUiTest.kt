package com.example.tallyingregister

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.lifecycle.Lifecycle
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class CoreFlowUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun createProjectSectionElementAndPersistTallyGestures() {
        continuePastWelcome()
        val suffix = System.currentTimeMillis()
        val projectName = "UI Report $suffix"
        val sectionName = "Overview $suffix"
        val elementName = "Patient $suffix"

        composeRule.onNodeWithText("New project", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Project name").performTextInput(projectName)
        composeRule.onNodeWithText("Save").performClick()

        composeRule.onNodeWithText("Add section", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Section name").performTextInput(sectionName)
        composeRule.onNodeWithText("Save").performClick()
        composeRule.onNodeWithText("New period").performClick()
        composeRule.onNodeWithContentDescription("Choose date").performClick()
        composeRule.onNodeWithText("Select").performClick()
        composeRule.onNodeWithText("Open period").performClick()
        composeRule.onNodeWithText(
            LocalDate.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault())),
            substring = true
        ).assertIsDisplayed()
        composeRule.onNodeWithText(sectionName, useUnmergedTree = true)
            .performTouchInput { click() }

        composeRule.onNodeWithContentDescription("Section actions").performClick()
        composeRule.onNodeWithText("Manage elements").performClick()
        composeRule.onNodeWithText("Add element", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Element name").performTextInput(elementName)
        composeRule.onNodeWithText("Save").performClick()
        composeRule.onNodeWithText("Done").performClick()

        composeRule.onNodeWithContentDescription("Increment $elementName")
            .performClick()
            .performClick()
            .performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("3").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("3").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Decrement $elementName")
            .performClick()
            .performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("1").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("1").assertIsDisplayed()

        composeRule.onNodeWithContentDescription(
            "$elementName, 1 tallies. Use the minus and plus buttons to change the count. Long press to adjust."
        ).performTouchInput { longClick() }
        composeRule.onNodeWithText("Quantity").performTextClearance()
        composeRule.onNodeWithText("Quantity").performTextInput("5")
        composeRule.onNodeWithText("Increment").performClick()
        val adjustedDescription =
            "$elementName, 6 tallies. Use the minus and plus buttons to change the count. Long press to adjust."
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription(adjustedDescription)
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.activityRule.scenario.onActivity {
            it.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.onNodeWithContentDescription("Report actions").performClick()
        composeRule.onNodeWithText("Show summary").performClick()
        composeRule.onNodeWithContentDescription("Export report").performClick()
        composeRule.onNodeWithText("Export CSV").assertIsDisplayed()
        composeRule.onNodeWithText("Export Excel (.xlsx)").assertIsDisplayed()
        composeRule.onNodeWithText("Export PDF").assertIsDisplayed()
    }

    @Test
    fun bottomNavigationOpensTemplatesSettingsAndBackup() {
        continuePastWelcome()
        composeRule.onNodeWithText("Projects").assertIsDisplayed()
        composeRule.onNodeWithText("Templates").performClick()
        composeRule.onNodeWithText("Project templates").assertIsDisplayed()
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("Text size: 100%").assertIsDisplayed()
        composeRule.onNodeWithText("Developer: Josephy Ng'omba", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Backup and restore").performClick()
        composeRule.onNodeWithText("Create backup").assertIsDisplayed()
        composeRule.onNodeWithText("Restore backup").assertIsDisplayed()
    }

    @Test
    fun monthlyProjectsShowSavedPeriodsAndFrequencyFiltersSeparateSameName() {
        continuePastWelcome()
        val projectName = "Malaria report ${System.currentTimeMillis()}"

        composeRule.onNodeWithText("New project", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Project name").performTextInput(projectName)
        composeRule.onNodeWithText("Reporting frequency").performClick()
        composeRule.onNodeWithContentDescription("Select reporting frequency monthly").performClick()
        composeRule.onNodeWithText("Save").performClick()

        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Add section", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Add section", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Section name").performTextInput("Cases")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.onNodeWithText("Cases", useUnmergedTree = true).performClick()
        composeRule.onNodeWithContentDescription("Section actions").performClick()
        composeRule.onNodeWithText("Manage elements").performClick()
        composeRule.onNodeWithText("Add element", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Element name").performTextInput("Positive")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNodeWithContentDescription("Increment Positive").performClick()

        composeRule.activityRule.scenario.onActivity {
            it.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.onNodeWithText("New period").performClick()
        composeRule.onNodeWithText("Month").performClick()
        composeRule.onNodeWithText("February").performClick()
        composeRule.onNodeWithText("February").assertIsDisplayed()
        composeRule.onNodeWithText("Year").performTextClearance()
        composeRule.onNodeWithText("Year").performTextInput("2024")
        composeRule.onNodeWithText("2024").assertIsDisplayed()
        composeRule.onNodeWithText("Period: Feb 2024").assertIsDisplayed()
        composeRule.onNodeWithText("Open period").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Feb 2024", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Feb 2024", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Cases", useUnmergedTree = true).performClick()
        composeRule.onNodeWithContentDescription("Increment Positive").performClick()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithContentDescription("View saved periods for $projectName")
            .performClick()
        composeRule.onNodeWithText("Feb 2024").assertIsDisplayed()
        composeRule.onNodeWithText(
            LocalDate.now().format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault()))
        ).assertIsDisplayed()
        composeRule.onAllNodesWithText("1 tallies · open").assertCountEquals(2)
        composeRule.onNodeWithText("Close").performClick()

        composeRule.onNodeWithText("New project", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Project name").performTextInput(projectName)
        composeRule.onNodeWithText("Reporting frequency").performClick()
        composeRule.onNodeWithContentDescription("Select reporting frequency weekly").performClick()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.onNodeWithContentDescription("Back").performClick()

        composeRule.onNodeWithContentDescription("Filter projects by weekly").performClick()
        composeRule.onNodeWithText(projectName).assertIsDisplayed()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("View saved periods (1)")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("View saved periods (1)").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Filter projects by monthly").performClick()
        composeRule.onNodeWithText(projectName).assertIsDisplayed()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("View saved periods (2)")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("View saved periods (2)").assertIsDisplayed()
    }

    @Test
    fun pinLockCanBeEnabledAndDisabledAfterVerification() {
        continuePastWelcome()
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("PIN lock").performClick()
        composeRule.onNodeWithText("Set PIN lock").assertIsDisplayed()
        composeRule.onNodeWithText("New PIN (6–12 digits)").performTextInput("123456")
        composeRule.onNodeWithText("Confirm new PIN").performTextInput("123456")
        composeRule.onNodeWithText("Answer 1").performTextInput("School A")
        composeRule.onNodeWithText("Answer 2").performTextInput("Friend B")
        composeRule.onNodeWithText("Answer 3").performTextInput("Job C")
        composeRule.onNodeWithText("Save PIN").performClick()
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText("Save your one-time recovery code")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Save your one-time recovery code").assertIsDisplayed()
        composeRule.onNodeWithText("Copy code and close").performClick()

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Tally Register is locked")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Forgot PIN?").performClick()
        composeRule.onNodeWithText("Answer recovery questions").performClick()
        composeRule.onNodeWithText("What was the name of your first school?")
            .performTextInput("School A")
        composeRule.onNodeWithText("What was the first name of a childhood friend?")
            .performTextInput("Friend B")
        composeRule.onNodeWithText("What was your first job?").performTextInput("Job C")
        composeRule.onNodeWithText("New PIN").performTextInput("654321")
        composeRule.onNodeWithText("Confirm new PIN").performTextInput("654321")
        composeRule.onNodeWithText("Reset PIN").performClick()
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText("Save your one-time recovery code")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Copy code and close").performClick()
        composeRule.onNodeWithText("PIN lock").performClick()
        composeRule.onNodeWithText("Current PIN").performTextInput("654321")
        composeRule.onNodeWithText("Turn off").performClick()
        composeRule.onNodeWithText("Projects").assertIsDisplayed()
    }

    private fun continuePastWelcome() {
        composeRule.onNodeWithText("Welcome to Tally Register").assertIsDisplayed()
        composeRule.onNodeWithText("Continue").performClick()
    }

}

package io.m365

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class NavigationTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun navigate() =
        with(rule) {
            onNodeWithContentDescription("Gauge settings").assertIsDisplayed().performClick()
            onNodeWithText("Done").performClick()
            onNodeWithText("Dashboard").performClick()
            onNodeWithText("Speed").assertIsDisplayed()
            onNodeWithText("Start").performClick()
            onNodeWithText("Xiaomi M365").assertIsDisplayed()
            onNodeWithText("RT Data").performClick()
            onNodeWithText("CAN").performClick()
            onNodeWithText("ESC / BMS").assertIsDisplayed()
            activityRule.scenario.recreate()
            onNodeWithText("ESC / BMS").assertIsDisplayed()
            Unit
        }

    @Test
    fun demoAndUnits() =
        with(rule) {
            onNodeWithText("Start").performClick()
            onNodeWithText("Pause").performScrollTo().performClick()
            onNodeWithText("Restart demo").performClick()
            onNodeWithText("Units").performScrollTo().performClick()
            activityRule.scenario.recreate()
            onNodeWithText("mph").assertExists()
            onNodeWithText("Units").performClick()
            onNodeWithText("Reset").performScrollTo().performClick()
            onNodeWithText("Confirm reset").performClick()
            onNodeWithText("0.0").assertExists()
            onNodeWithText("Restart demo").performScrollTo().performClick()
            onNodeWithText("RT Data").performClick()
            onNodeWithContentDescription("Page 3").assertIsSelected()
            onRoot().performTouchInput { swipeLeft() }
            onNodeWithContentDescription("Page 4").assertIsSelected()
            onNodeWithContentDescription("Page 1").performClick()
            onNodeWithText("Overview").assertIsDisplayed()
            Unit
        }

    @Test
    fun unavailable() =
        with(rule) {
            onNodeWithText("Start").performClick()
            onNodeWithText("Demo mode").performClick()
            onNodeWithText("Dashboard").performClick()
            onNodeWithText("-- A").assertExists()
            onAllNodesWithText("Disconnected — Tap to scan").onLast().performClick()
            onNodeWithText("Scan").assertExists()
            onNodeWithText("Demo mode").performClick()
            Unit
        }
}

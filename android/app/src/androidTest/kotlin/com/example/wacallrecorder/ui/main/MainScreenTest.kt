package com.example.wacallrecorder.ui.main

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.wacallrecorder.MainActivity
import org.junit.Rule
import org.junit.Test

class MainScreenTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun appTitle_isDisplayed() {
    composeTestRule.onNodeWithText("Call Record").assertExists()
  }
}
